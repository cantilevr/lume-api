# Remove the photo

## What it does

The seller removes a wine's photo. Its file is left for `listing`'s daily sweep. Removing a photo
the wine doesn't have writes nothing, but a stale version is still refused.

## Who

`cellar:photos:remove`, held by `OWNER`.

## The endpoint

`DELETE /accounts/{accountId}/cellar/wines/{wineId}/photo?version=7`, with `Idempotency-Key`. It
answers 200 with the wine.

## The command

`RemovePhoto.Command : Command<WineView>, ForAccount`, with the account, the wine and the version. It
calls `WineStore.removePhoto`, which locks the wine, calls `ListingApi.removePhoto`, and raises the
wine's version when its `ListingChange` says the listing had a photo.

When something changed, it publishes `WineChanged`, which reaches the account's streams.

## Refusals

| Status | Code | When |
|---|---|---|
| 400 | `request.malformed`, field `version`: `request.field.malformed` | No `?version=` |
| 409 | `conflict.stale` | The wine changed since that version |
| 404 | `cellar.wine.not_found` | No wine with that id in the account |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Console
  participant D as Dispatcher
  participant UC as RemovePhoto
  participant St as WineStore
  participant LA as ListingApi
  participant Repo as WineRepository
  participant P as EventPublisher
  participant FI as FileIntake
  participant DB as Postgres
  C->>D: DELETE .../wines/[wineId]/photo?version=7, through WineFileController
  D->>D: cellar:photos:remove, Cellar on, claim under the account
  D->>UC: execute(command)
  UC->>St: removePhoto(account, wine, version)
  St->>Repo: lock(account, wine), compare versions
  St->>LA: removePhoto(account, wine)
  opt the listing had a photo
    St->>Repo: update(wine), raising the version
    St->>P: publish(WineChanged), stored in the same transaction
  end
  St->>DB: commit
  UC->>FI: publicUrl(sheet), when the wine has one
  UC-->>C: 200, the wine
```
