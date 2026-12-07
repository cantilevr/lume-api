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
import's `FileRules`, which `cellar` declares.

## Refusals

| Status | Code | When |
|---|---|---|
| 422 | `request.invalid`, field `contentType`: `cellar.import.wrong_type` | Not one of the six |
| 422 | `request.invalid`, field `size`: `cellar.import.too_large` | Over 10 MB |
