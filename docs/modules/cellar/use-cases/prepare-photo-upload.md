# Prepare a photo upload

## What it does

The seller asks to upload a wine's photo. The API checks the declared type and size against
`listing`'s photo rules, and answers with a presigned URL under a pending key of the account's. It
writes nothing, and doesn't read the wine: changing the photo does.

## Who

`cellar:photos:upload`, held by `OWNER`.

## The endpoint

`POST /accounts/{accountId}/cellar/wines/{wineId}/photo/upload`

| Request field | Type | Rule |
|---|---|---|
| `contentType` | Text | `image/png`, `image/jpeg` or `image/webp` |
| `size` | Number | Bytes, at most 5 MB |

It answers 200 with `url`, `key` and `expiresAt`, 10 minutes ahead, as preparing a logo does.

## The query

`PreparePhotoUpload.Query : Query<Upload>, ForAccount`, with the account, the wine named in the
path, though it isn't read, and the declared type and size. It calls
`FileIntake.prepareUpload(account, ListingApi.photoRules, contentType, size, PUBLIC)`.

## Refusals

| Status | Code | When |
|---|---|---|
| 422 | `request.invalid`, field `contentType`: `listing.photo.wrong_type` | Not PNG, JPEG or WebP |
| 422 | `request.invalid`, field `size`: `listing.photo.too_large` | Over 5 MB |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Console
  participant D as Dispatcher
  participant UC as PreparePhotoUpload
  participant FI as FileIntake
  participant FS as FileStore
  C->>D: POST .../wines/[wineId]/photo/upload, through WineFileController
  D->>D: cellar:photos:upload, Cellar on, never claimed
  D->>UC: execute(query)
  UC->>FI: prepareUpload(account, ListingApi.photoRules, contentType, size, PUBLIC)
  alt wrong type or too large
    UC-->>C: 422, on contentType or size
  end
  FI->>FS: signUpload(a pending key, the type's media type, 10 minutes)
  UC-->>C: 200, url, key and expiresAt
```
