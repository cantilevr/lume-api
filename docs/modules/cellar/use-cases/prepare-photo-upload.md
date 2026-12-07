# Prepare a photo upload

## What it does

The seller asks to upload a wine's photo. The API checks the declared type and size against
`catalogue`'s photo rules, and answers with a presigned URL under a pending key of the account's. It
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

`PreparePhotoUpload.Query : Query<Upload>, ForAccount`. It calls
`FileIntake.prepareUpload(account, CatalogueApi.photoRules, contentType, size)`.

## Refusals

| Status | Code | When |
|---|---|---|
| 422 | `request.invalid`, field `contentType`: `catalogue.photo.wrong_type` | Not PNG, JPEG or WebP |
| 422 | `request.invalid`, field `size`: `catalogue.photo.too_large` | Over 5 MB |

## The flow

As preparing a logo (see `account/use-cases/prepare-logo-upload.md`), through `FileIntake` with the
photo's rules.
