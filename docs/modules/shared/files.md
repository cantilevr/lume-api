# Files

```mermaid
classDiagram
  class FileStore {
    <<interface>>
    +signUpload(key, contentType, ttl) URL
    +describe(key) StoredFile?
    +copy(from, to)
    +delete(key)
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
