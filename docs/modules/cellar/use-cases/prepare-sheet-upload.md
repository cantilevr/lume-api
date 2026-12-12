# Prepare a technical sheet upload

## What it does

The seller asks to upload a wine's technical sheet. As preparing a photo (see
`prepare-photo-upload.md`), with the sheet's rules: a PDF, up to 10 MB.

## Who

`cellar:sheets:upload`, held by `OWNER`.

## The endpoint

`POST /accounts/{accountId}/cellar/wines/{wineId}/sheet/upload`, with `contentType`
(`application/pdf`) and `size` (at most 10 MB, 10485760 bytes). It answers 200 with `url`, `key` and
`expiresAt`.

## The query

`PrepareSheetUpload.Query : Query<Upload>, ForAccount`, with the account, the wine named in the
path, though it isn't read, and the declared type and size. It calls
`FileIntake.prepareUpload(account, Wine.SHEET_RULES, contentType, size, PUBLIC)`, the sheet's
`FileRules`, which `cellar`'s domain declares.

## Refusals

| Status | Code | When |
|---|---|---|
| 422 | `request.invalid`, field `contentType`: `cellar.sheet.wrong_type` | Not a PDF |
| 422 | `request.invalid`, field `size`: `cellar.sheet.too_large` | Over 10 MB |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Console
  participant D as Dispatcher
  participant UC as PrepareSheetUpload
  participant FI as FileIntake
  participant FS as FileStore
  C->>D: POST .../wines/[wineId]/sheet/upload, through WineFileController
  D->>D: cellar:sheets:upload, Cellar on, never claimed
  D->>UC: execute(query)
  UC->>FI: prepareUpload(account, Wine.SHEET_RULES, contentType, size, PUBLIC)
  alt wrong type or too large
    UC-->>C: 422, on contentType or size
  end
  FI->>FS: signUpload(a pending key, application/pdf, 10 minutes)
  UC-->>C: 200, url, key and expiresAt
```
