# Files

```mermaid
classDiagram
  class FileKey {
    <<value class>>
    +String value
  }
  class FileStore {
    <<interface>>
    +signUpload(key, contentType, ttl) URL
    +describe(key) StoredFile?
    +copy(from, to)
    +delete(key)
    +list(prefix) List~StoredFileInfo~
    +publicUrl(key) URL
    +signDownload(key, ttl) URL
  }
  class SpacesFileStore
  SpacesFileStore ..|> FileStore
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
    +detect(firstBytes)$ FileType?
  }
  class FileRules {
    +Set~FileType~ types
    +Long maxSize
    +check(file) FileType
  }
  class Upload {
    +URL url
    +FileKey key
    +Instant expiresAt
  }
  class FileKeys {
    +pending(account)$ FileKey
    +final(account, module, type)$ FileKey
  }
  FileRules ..> FileType
  FileRules ..> StoredFile
```

- `FileType` recognises a file by its first bytes, never by its name or declared type.
- Each module declares the `FileRules` of its kinds of file.
- Keys are `pending/accounts/<accountId>/<uuid>` until accepted, then `accounts/<accountId>/<module>/<uuid>.<ext>`, so an
  account's files are one prefix.
- `publicUrl(key)` is the configured base address, `lume.files.public-base-url`, plus the key. The base
  is `files.<domain>`, served through Spaces' CDN; until the domain exists, the CDN's own address.
  Moving the files changes this one setting; stored keys never change.
