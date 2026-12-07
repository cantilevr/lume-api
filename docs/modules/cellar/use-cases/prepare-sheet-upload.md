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

`PrepareSheetUpload.Query : Query<Upload>, ForAccount`. It calls `FileIntake.prepareUpload` with the
sheet's `FileRules`, which `cellar` declares.

## Refusals

| Status | Code | When |
|---|---|---|
| 422 | `request.invalid`, field `contentType`: `cellar.sheet.wrong_type` | Not a PDF |
| 422 | `request.invalid`, field `size`: `cellar.sheet.too_large` | Over 10 MB |
