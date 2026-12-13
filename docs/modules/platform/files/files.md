# Files

```mermaid
classDiagram
  class FileKey {
    <<value class>>
    +String value
  }
  class FileStore {
    <<interface>>
    +signUpload(key, contentType, ttl) URI
    +describe(key) StoredFile?
    +copy(file, to, type) Boolean
    +delete(key)
    +list(prefix) List~StoredFileInfo~
    +publicUrl(key) URI
    +signDownload(key, ttl) URI
    +read(key, maxSize) ByteArray
  }
  class R2FileStore
  R2FileStore ..|> FileStore
  class FilesSettings {
    <<lume.files>>
    +String bucket
    +String privateBucket
    +URI endpoint
    +String accessKeyId
    +String secretAccessKey
    +URI publicBaseUrl
  }
  class FilesConfig {
    +s3Client(settings) S3Client
    +s3Presigner(settings) S3Presigner
  }
  R2FileStore --> FilesSettings
  R2FileStore ..> OutsideCalls : one line and timing per call
  FilesConfig ..> FilesSettings
  class StoredFile {
    +FileKey key
    +Long size
    +ByteArray firstBytes
    +String etag
  }
  class StoredFileInfo {
    +FileKey key
    +Long size
    +Instant modifiedAt
  }
  class FileType {
    <<enum>>
    PNG
    JPEG
    WEBP
    PDF
    XLSX
    CSV
    +String mediaType
    +String extension
    +SIGNATURE_LENGTH$ 16
    +detect(firstBytes)$ FileType?
    +ofMediaType(mediaType)$ FileType?
  }
  class FileRules {
    +Set~FileType~ types
    +Long maxSize
    -String wrongType
    -String tooLarge
    +String notUploaded
    +checkDeclared(contentType, size) FileType
    +check(file) FileType
  }
  class Upload {
    +URI url
    +FileKey key
    +Instant expiresAt
  }
  class FileKeys {
    +pending(account, visibility)$ FileKey
    +final(account, module, type, visibility)$ FileKey
    +pendingPrefix(account, visibility)$ String
    +prefix(account, module)$ String
  }
  FileRules ..> FileType
  FileRules ..> StoredFile
  class FileIntake {
    +prepareUpload(account, rules, contentType, size, visibility) Upload
    +accept(account, module, pendingKey, rules, visibility) FileKey
    +acceptAll(account, module, pendingKeys, rules, visibility) List~FileKey~
    +unused(account, module, current, visibility) List~FileKey~
    +delete(keys)
    +publicUrl(key) URI
  }
  FileIntake --> FileStore
  FileIntake ..> FileRules
  FileIntake ..> FileKeys
  class Visibility {
    <<enum>>
    PUBLIC
    PRIVATE
  }
  FileIntake ..> Visibility
```

- `FileType` recognises a file by its first bytes, never by its name or declared type. An XLSX is
  recognised by a ZIP's signature, so any ZIP (an ODS, a DOCX) passes as one, and the import's reader
  fails on it later. A CSV has no signature: `detect` tries every other type first, then takes as a
  CSV a file whose first bytes are UTF-8 text, a byte-order mark allowed and a character cut at the
  end allowed, with no control characters but tab, carriage return and line feed. An empty file is
  no type. `ofMediaType` finds the type an app declares, ignoring case and spaces, for checking it
  before an upload; a CSV is declared as `text/csv`, `text/plain` or `application/vnd.ms-excel`, as
  browsers do, and signed as the type declared.
- Each module declares the `FileRules` of its kinds of file, with the codes it refuses with.
  `checkDeclared` checks what an app declares before it uploads; `check` checks the stored file, its
  type read from its first bytes. Each checks the type, then the size: a type not in `types` throws
  `InvalidValue(wrongType)`, with `allowed`, the types' media types; a size over `maxSize` throws
  `InvalidValue(tooLarge)`, with `max`, in bytes. The module wraps it in a field error for its own
  field, since that differs by use case (`contentType`, `size`, `key` or `keys[2]`).
- Keys are `pending/accounts/<accountId>/<uuid>` until accepted, then `accounts/<accountId>/<module>/<uuid>.<ext>`, so an
  account's files are one prefix. The UUID is a random (v4) one, so a public key can't be guessed;
  `<module>` is the `Module`'s key, and `<ext>` the type's extension (`png`, `jpg`, `webp`, `pdf`,
  `xlsx`, `csv`). A private file's key starts with `private/`, pending ones too:
  `private/pending/accounts/<accountId>/<uuid>`, then `private/accounts/<accountId>/<module>/<uuid>.<ext>`.
  `pendingPrefix` and `prefix` give the two prefixes, for checking a key's owner and for `list`.
- `publicUrl(key)` is the configured base address, `lume.files.public-base-url`, plus the key. The base
  is `https://files.lumeserve.com`, the public bucket's custom domain in Cloudflare.
  Moving the files changes this one setting; stored keys never change.
- `R2FileStore` talks to R2 through the AWS SDK v2, at R2's S3 address (`lume.files.endpoint`), with
  region `auto`, path-style addresses, and checksums only where an operation requires one. Its
  clients are made by `FilesConfig` and make no call at startup.
  - The client connects within 2 seconds (the SDK's default), gives each attempt 3 seconds and each
    call 8 seconds in all, with the SDK's standard retries, 3 attempts. A request that makes three
    calls, as changing a logo does, so answers within about 24 seconds, past the client's 10 seconds
    for a call: the app then sees 409 `command.in_progress`, and the change may still land
    ([OpenAPI](../web/openapi.md)).
  - `signUpload` presigns a `PUT` that signs the `Content-Type`, so the upload must send the type
    declared. The size isn't signed, so nothing enforces it at upload (see `patterns/files.md`).
  - `describe` is a `HEAD` for the size and the ETag, then a ranged `GET` of the first
    `SIGNATURE_LENGTH` (16) bytes of that same version (`If-Match`), skipped for an empty file.
    Nothing at the key is `null`, and so is a file replaced or deleted between the two calls.
  - `copy` is R2's own copy, so the bytes never pass through the API. It copies only the version
    `describe` read (`x-amz-copy-source-if-match`), and answers `false` if the file was replaced or
    deleted since: the presigned URL can be used again for 10 minutes, so without it a file could be
    swapped for an unchecked one between the check and the copy. The module refuses that as not
    uploaded. The copy is stored with the detected type's media type (`REPLACE`), not the one the
    app declared, so a file is served as what it really is.
  - `list` reads every page of the prefix. Each file's `modifiedAt` is R2's `LastModified`; a
    `copy` writes a new object, so a copied file's is the time of the copy.
  - `signUpload`, `signDownload` and `publicUrl` are made in memory, with no call to R2.
- Each call to R2 goes through `OutsideCalls`: one line and one `lume.outside.call` timing, service
  `r2`, operation `head_object`, `get_object`, `copy_object`, `delete_object` or `list_objects`. A
  404 or 412 (the file is gone, or changed) is an answer, `done`; any other refusal or error is
  `failed`, and is thrown.
- A call R2 doesn't answer, after the retries, is thrown as `Unavailable` (`server.unavailable`, a
  503; see `error/errors.md`), with the SDK's failure as its cause: a timeout, a 5xx, or a
  connection that fails (an `SdkClientException` caused by an `IOException`), or, for the ranged
  `GET`, an `IOException` while its first bytes are read. That read is outside the SDK's call
  timeout, bounded only by the socket's 30 seconds, but it's 16 bytes. Any other failure, such
  as a 403 for wrong credentials, is thrown as it is, and answered as a 500.
- **`FileIntake`** is how a module takes in a kind of file, so modules don't each copy the logo's
  code. It does what `account`'s `LogoFiles` describes, for any module, rules and visibility. It throws
  `InvalidValue` with the rules' codes, and the use case wraps it in a field error on its own field,
  as `LogoFiles`' callers do:
  - `prepareUpload` checks what the app declares against the rules (`wrongType`, `tooLarge`) and signs
    a fresh pending key for 10 minutes, a private one for a private file;
  - `accept` refuses with the rules' `notUploaded` a key that isn't exactly the account's pending
    prefix for that visibility and a UUID, nothing at the key, or a file replaced while it was checked; then checks the
    file's type and size, and copies it under the module's prefix, public or private, as its real
    type;
  - `acceptAll` accepts several files at once, each on its own virtual thread, so 10 files take about
    as long as one, within the client's 30 seconds. It collects every file's refusal, by its index,
    and throws them together, so the use case reports each on `keys[i]`;
  - `unused` lists the module's prefix, public or private, and answers every key not in `current`
    written a day or more ago, and `delete` deletes them, for the module's daily sweep;
  - `publicUrl` is `FileStore.publicUrl`, for a public file.

  Until Import, files are public only: `FileKeys` and `FileIntake` take no `visibility`, and there
  is no `acceptAll`, no `FileStore.read` and no private bucket. `unused`'s `current` is a set of
  keys, since a module may point to several.

  A module may accept a file under another's prefix with that module's rules: `cellar` accepts a
  wine's photo under `listing`'s, with `ListingApi.photoRules`. `account`'s logo stays on
  `LogoFiles` in this release; moving it is a task of its own.
- **`UploadResponse`**, in `platform`'s web adapter, is what every endpoint that prepares an upload
  answers: `url`, `key` and `expiresAt`, from an `Upload`, so the spec has one schema for them all.
- **Private files are in a bucket of their own,** `lume.files.private-bucket`, with no public address,
  so no rule at the edge has to keep them hidden. `R2FileStore` sends every call for a key starting
  with `private/` to it, and every other to the public bucket, so a module names a file by its key
  alone; a copy never crosses buckets, since a private file is uploaded to a private pending key.
  lume-infra makes the bucket, with the same credentials and the same CORS rule for Console's
  uploads. Private files are read only by the API, through `read`, or through a short-lived signed
  link it hands out after checking permission.
- **`read(key, maxSize)`** reads a whole file, up to `maxSize`, for the API's own use, such as an
  import's reader. A file over `maxSize` is a bug, since every file read was accepted under rules with
  a smaller limit. It goes through `OutsideCalls` as `get_object`.
