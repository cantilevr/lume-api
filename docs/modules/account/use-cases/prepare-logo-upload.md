# Prepare a logo upload

## What it does

A member asks to upload a new logo. The API checks the declared type and size, and answers with a
presigned URL to upload it straight to R2, under a pending key of the account's (see `files.md`).
It writes nothing.

## Who

`account:logo:upload`, held by `OWNER`.

## The endpoint

`POST /accounts/{accountId}/logo/upload`, sent with `POST` since each call returns a new URL that
mustn't be cached.

| Request field | Type | Rule |
|---|---|---|
| `contentType` | Text | `image/png`, `image/jpeg` or `image/webp` |
| `size` | Number | Bytes, at most 2 MB |

It answers 200 with `url`, `key` and `expiresAt`, 10 minutes ahead. The URL signs the declared type
as its media type, lowercase (`image/png`), which the upload must send as its `Content-Type`.

## The query

`PrepareLogoUpload.Query : Query<Upload>, ForAccount`. A query: it only signs.

```mermaid
classDiagram
  class PrepareLogoUpload {
    <<QueryUseCase>>
    +permission LOGO_UPLOAD
    +execute(Query) Upload
  }
  class PrepareLogoUpload_Query {
    +AccountId account
    +String contentType
    +Long size
  }
  PrepareLogoUpload ..> PrepareLogoUpload_Query
  PrepareLogoUpload --> LogoFiles
```

## Refusals

| Status | Code | When |
|---|---|---|
| 422 | `request.invalid`, field `contentType`: `account.logo.wrong_type` | Not PNG, JPEG or WebP |
| 422 | `request.invalid`, field `size`: `account.logo.too_large` | Over 2 MB |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Client
  participant Ctl as AccountController
  participant D as Dispatcher
  participant G as PermissionGate
  participant UC as PrepareLogoUpload
  participant LF as LogoFiles
  participant FS as FileStore
  C->>Ctl: POST /accounts/[accountId]/logo/upload
  Ctl->>D: ask(PrepareLogoUpload.Query)
  D->>G: allows(PersonActor, the account, account:logo:upload)
  G-->>D: yes
  D->>UC: execute(query), never claimed
  UC->>LF: prepareUpload(account, contentType, size)
  LF->>LF: check the logo's FileRules against what was declared
  LF->>LF: FileKeys.pending(account, PUBLIC)
  LF->>FS: signUpload(key, the type's media type, 10 minutes)
  FS-->>LF: the URL, signed in memory
  LF-->>UC: Upload
  UC-->>D: Upload
  D-->>Ctl: Upload
  Ctl-->>C: 200, url, key and expiresAt
```

The client then uploads the file to that URL, straight to R2, and changes the logo with the key.
