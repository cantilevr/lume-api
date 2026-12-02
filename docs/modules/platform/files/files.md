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
    +copy(from, to)
    +delete(key)
    +list(prefix) List~StoredFileInfo~
    +publicUrl(key) URI
    +signDownload(key, ttl) URI
  }
  class R2FileStore
  R2FileStore ..|> FileStore
  class FilesSettings {
    <<lume.files>>
    +String bucket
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
    +String mediaType
    +String extension
    +SIGNATURE_LENGTH$ 16
    +detect(firstBytes)$ FileType?
  }
  class FileRules {
    +Set~FileType~ types
    +Long maxSize
    -String wrongType
    -String tooLarge
    +check(file) FileType
  }
  class Upload {
    +URI url
    +FileKey key
    +Instant expiresAt
  }
  class FileKeys {
    +pending(account)$ FileKey
    +final(account, module, type)$ FileKey
    +pendingPrefix(account)$ String
    +prefix(account, module)$ String
  }
  FileRules ..> FileType
  FileRules ..> StoredFile
```

- `FileType` recognises a file by its first bytes, never by its name or declared type.
- Each module declares the `FileRules` of its kinds of file, with the codes it refuses with.
  `check` reads the type from the first bytes, then the size: a type not in `types` throws
  `InvalidValue(wrongType)`, with `allowed`, the types' media types; a size over `maxSize` throws
  `InvalidValue(tooLarge)`, with `max`, in bytes. The module wraps it in a field error for its own
  field, since that differs by use case (`contentType`, `size` or `key`).
- Keys are `pending/accounts/<accountId>/<uuid>` until accepted, then `accounts/<accountId>/<module>/<uuid>.<ext>`, so an
  account's files are one prefix. The UUID is a random (v4) one, so a public key can't be guessed;
  `<module>` is the `Module`'s key, and `<ext>` the type's extension (`png`, `jpg`, `webp`, `pdf`).
  `pendingPrefix` and `prefix` give the two prefixes, for checking a key's owner and for `list`.
- `publicUrl(key)` is the configured base address, `lume.files.public-base-url`, plus the key. The base
  is `https://files.lumeserve.com`, the public bucket's custom domain in Cloudflare.
  Moving the files changes this one setting; stored keys never change.
- `R2FileStore` talks to R2 through the AWS SDK v2, at R2's S3 address (`lume.files.endpoint`), with
  region `auto`, path-style addresses, and checksums only where an operation requires one. Its
  clients are made by `FilesConfig` and make no call at startup.
  - `signUpload` presigns a `PUT` that signs the `Content-Type`, so the upload must send the type
    declared. The size isn't signed: R2 doesn't enforce it at upload (see `patterns/files.md`).
  - `describe` is a `HEAD` for the size, then a ranged `GET` of the first `SIGNATURE_LENGTH` (16)
    bytes, skipped for an empty file. Nothing at the key is `null`.
  - `copy` is R2's own copy, so the bytes never pass through the API. `list` reads every page of the
    prefix.
  - `signUpload`, `signDownload` and `publicUrl` are made in memory, with no call to R2.
- Each call to R2 goes through `OutsideCalls`: one line and one `lume.outside.call` timing, service
  `r2`, operation `head_object`, `get_object`, `copy_object`, `delete_object` or `list_objects`. A
  `HEAD` answered 404 is an answer, `done`; any other refusal or error is `failed`, and is thrown.
