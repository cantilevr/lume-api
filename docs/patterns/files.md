# Files

How files (logos, photos, documents) are uploaded, accepted and read. Files live in Cloudflare
R2; the API stores only a reference to each.

## Uploading

```mermaid
sequenceDiagram
  autonumber
  participant App
  participant API
  participant S as R2
  App->>API: ask to upload a logo: its type and size
  API->>API: check type and size are allowed, then sign
  API-->>App: a presigned upload URL, for a key under pending/, valid 10 minutes
  App->>S: upload the file straight to R2
  App->>API: ChangeLogo, with the pending key
  API->>S: read the file's size and first bytes
  API->>API: check it really is a PNG, JPEG or WebP, up to 2 MB
  API->>S: copy it to its final key
  API->>API: the command saves the reference
```

- The API never carries a file's bytes: apps upload straight to R2, with a presigned URL. Presigned
  URLs work only at R2's own S3 address, never at the custom domain.
- Each kind of file has its own upload endpoint, in the module that owns it, such as
  `POST /accounts/{accountId}/logo/upload`. It's a query use case with its own permission
  (`account:logo:upload`): it only signs, and writes nothing. It's sent with `POST`, since each call
  returns a new URL that mustn't be cached.
- The module sets each kind's rules: its types and its largest size.
- A file enters lume only when a command accepts it. The command reads the file's size and first
  bytes, refuses it with a field error (such as `account.logo.wrong_type`) if they don't match the
  rules, and copies it to its final key, with the type it really is. The type the app declared is
  never trusted. The copy is of the version it checked: a file replaced since is refused as not
  uploaded, since the presigned URL can be used again until it expires.
- A pending key belongs to its account: `pending/accounts/<accountId>/<uuid>`. A command refuses a
  key from another account's prefix, or of any other shape, as not uploaded.
- Anything under `pending/` isn't lume's data yet. R2 deletes it after a day, by a lifecycle rule.
- A file no row points to any more (replaced, removed, or copied by a command that then failed) is
  deleted by its module's daily job, which lists the module's files and deletes those no row points to
  that were written a day or more ago. The day keeps a file a change in progress has just copied; a
  file replaced or removed goes in the next sweep. Replacing or removing a file never deletes it; only
  the sweep does.
- When R2 doesn't answer, the request answers 503 `server.unavailable`, and a command's claim is
  released, so the client's retry runs it again.
- The bucket allows uploads from `console.lumeserve.com` through CORS.
- The size isn't enforced at upload time: the presigned URL signs the type, not the size. The
  command's check catches a file that's too large.

## Reading

| Kind | Such as | Read through |
|---|---|---|
| Public | Logos, photos guests see | A public URL, whose key holds a random UUID |
| Private | Exports, invoices | A short-lived presigned link, handed out by the API after checking permission |
