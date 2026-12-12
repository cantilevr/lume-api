# Change the photo

## What it does

The seller sets a wine's photo to a file they uploaded. The API checks the file itself, copies it
under `listing`'s prefix and sets it on the wine's listing. The old photo is left for `listing`'s
daily sweep.

## Who

`cellar:photos:change`, held by `OWNER`.

## The endpoint

`PUT /accounts/{accountId}/cellar/wines/{wineId}/photo`, with `Idempotency-Key`.

| Request field | Type | Rule |
|---|---|---|
| `version` | Number | Required: the wine's version the client saw |
| `key` | Text | The pending key the upload was prepared with |

It answers 200 with the wine.

## The command

`ChangePhoto.Command : Command<WineView>, ForAccount`.

```mermaid
classDiagram
  class ChangePhoto {
    <<CommandUseCase>>
    +permission PHOTOS_CHANGE
    +execute(Command) WineView
  }
  class ChangePhoto_Command {
    +AccountId account
    +ListingId wine
    +Long version
    +FileKey pendingKey
  }
  ChangePhoto ..> ChangePhoto_Command
  ChangePhoto --> FileIntake : accept, under listing's prefix
  ChangePhoto --> WineStore
  ChangePhoto --> FileIntake : publicUrl, for the sheet
  ChangePhoto ..> ListingApi : photoRules
  ChangePhoto ..> FileRefusals : the refusal, on key
```

## Refusals

| Status | Code | When |
|---|---|---|
| 422 | `request.invalid`, field `key`: `listing.photo.not_uploaded` | Nothing at the key, a key of another shape or account, or a file replaced while it was checked |
| 422 | `request.invalid`, field `key`: `listing.photo.wrong_type` | Not really a PNG, JPEG or WebP |
| 422 | `request.invalid`, field `key`: `listing.photo.too_large` | Over 5 MB |
| 409 | `conflict.stale` | The wine changed since that version |
| 404 | `cellar.wine.not_found` | No wine with that id in the account |
| 503 | `server.unavailable` | R2 didn't answer. The claim is released, so a retry runs it again |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Console
  participant D as Dispatcher
  participant UC as ChangePhoto
  participant FI as FileIntake
  participant FS as FileStore
  participant St as WineStore
  participant LA as ListingApi
  participant P as EventPublisher
  C->>D: PUT .../wines/[wineId]/photo, through WineFileController
  D->>D: cellar:photos:change, Cellar on, claim under the account
  D->>UC: execute(command)
  UC->>FI: accept(account, listing, pendingKey, photoRules), outside any transaction
  FI->>FS: describe, check, copy to accounts/[id]/listing/[uuid].[ext]
  FI-->>UC: the final key
  UC->>St: changePhoto(account, wine, version, key)
  St->>St: lock the wine, compare versions
  St->>LA: changePhoto(account, wine, key)
  LA-->>St: ListingChange
  St->>St: update the wine, raising its version
  St->>P: publish(WineChanged), stored in the same transaction
  St-->>UC: WineRecord
  UC->>FI: publicUrl(sheet), when the wine has one
  UC-->>C: 200, the wine
```

If the transaction is refused after the copy, the copied file is left for the sweep.
