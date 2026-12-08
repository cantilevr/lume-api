# Prepare an import upload

## What it does

The seller asks to upload one of the files to import: a spreadsheet, a PDF or a photo of labels. As
preparing a photo (see `prepare-photo-upload.md`), with the import's rules. Each file is prepared on
its own.

## Who

`cellar:imports:upload`, held by `OWNER`.

## The endpoint

`POST /accounts/{accountId}/cellar/imports/upload`, with `contentType` and `size`. It answers 200 with
`url`, `key` and `expiresAt`.

| Request field | Type | Rule |
|---|---|---|
| `contentType` | Text | XLSX, CSV, PDF, PNG, JPEG or WebP |
| `size` | Number | Bytes, at most 10 MB |

## The query

`PrepareImportUpload.Query : Query<Upload>, ForAccount`. It calls `FileIntake.prepareUpload` with the
import's `FileRules`, which `cellar` declares, and `PRIVATE`: the seller uploads straight to the
private bucket, under `private/pending/accounts/<id>/`, and the import copies it to its private key
when it starts.

## Refusals

| Status | Code | When |
|---|---|---|
| 422 | `request.invalid`, field `contentType`: `cellar.import.wrong_type` | Not one of the six |
| 422 | `request.invalid`, field `size`: `cellar.import.too_large` | Over 10 MB |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Console
  participant D as Dispatcher
  participant UC as PrepareImportUpload
  participant FI as FileIntake
  participant FS as FileStore
  C->>D: POST .../cellar/imports/upload, through ImportController
  D->>D: cellar:imports:upload, Cellar on, never claimed
  D->>UC: execute(query)
  UC->>FI: prepareUpload(account, importRules, contentType, size, PRIVATE)
  FI->>FS: signUpload(a pending key, the type's media type, 10 minutes)
  UC-->>C: 200, url, key and expiresAt
```
