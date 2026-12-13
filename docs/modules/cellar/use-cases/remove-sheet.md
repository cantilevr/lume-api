# Remove the technical sheet

## What it does

The seller removes a wine's technical sheet. Its file is left for `cellar`'s daily sweep. Removing a
sheet the wine doesn't have writes nothing, but a stale version is still refused.

## Who

`cellar:sheets:remove`, held by `OWNER`.

## The endpoint

`DELETE /accounts/{accountId}/cellar/wines/{wineId}/sheet?version=7`, with `Idempotency-Key`. It
answers 200 with the wine.

## The command

`RemoveSheet.Command : Command<WineView>, ForAccount`, with the account, the wine and the version. It
calls `WineStore.removeSheet`, which locks the wine, clears the key with `wine.removeSheet`, reads its
listing with `ListingApi.get`, and raises the wine's version when it had a sheet. Its `sheetUrl` is
then always `null`; it still goes through `FileIntake.publicUrl`, as every use case answering a wine
does.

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
  participant UC as RemoveSheet
  participant St as WineStore
  participant Repo as WineRepository
  participant LA as ListingApi
  participant P as EventPublisher
  participant DB as Postgres
  participant FI as FileIntake
  C->>D: DELETE .../wines/[wineId]/sheet?version=7, through WineFileController
  D->>D: cellar:sheets:remove, Cellar on, claim under the account
  D->>UC: execute(command)
  UC->>St: removeSheet(account, wine, version)
  St->>Repo: lock(account, wine), compare versions
  St->>St: wine.removeSheet()
  St->>LA: get(account, wine)
  opt it had a sheet
    St->>Repo: update(wine), raising the version
    St->>P: publish(WineChanged), stored in the same transaction
  end
  St->>DB: commit
  UC->>FI: publicUrl(sheet), when the wine has one
  UC-->>C: 200, the wine
```
