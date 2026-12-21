# Unpublish a wine

## What it does

The seller takes a wine off the shared link, back to a draft, keeping everything: to hide a wine
that's sold out, since stock isn't kept. Unpublishing a draft changes nothing.

## Who

`cellar:wines:unpublish`, held by `OWNER`; open to agents.

## The endpoint

`DELETE /accounts/{accountId}/cellar/wines/{wineId}/published?version=7`, with `Idempotency-Key`. It
answers 200 with the wine.

## The tool

`cellar_unpublish_wine`, `UnpublishWineTool` (see `../mcp.md`). The account is the agent's own. It
takes `WineVersionInput`, the wine's `wineId` and the `version` it read, and answers as the endpoint
does, its refusals as tool errors with the same codes. It's marked idempotent: a repeat of an
unpublishing that landed carries a stale version, and is refused `conflict.stale`, changing nothing;
unpublishing a draft at its version changes nothing.

## The command

`UnpublishWine.Command : Command<WineView>, ForAccount`, with the account, the wine and the version.
It calls `WineStore.unpublish`, which writes only when the wine was published.

When something changed, it publishes `WineUnpublished`, which reaches the account's streams.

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
  participant UC as UnpublishWine
  participant St as WineStore
  participant LA as ListingApi
  participant Repo as WineRepository
  participant P as EventPublisher
  participant FI as FileIntake
  participant DB as Postgres
  C->>D: DELETE .../wines/[wineId]/published?version=7, through WineController
  D->>D: cellar:wines:unpublish, Cellar on, claim under the account
  D->>UC: execute(command)
  UC->>St: unpublish(account, wine, version)
  St->>Repo: lock(account, wine), compare versions
  St->>LA: get(account, wine), for the view
  St->>St: wine.unpublish()
  opt it was published
    St->>Repo: update(wine), raising the version
    St->>P: publish(WineUnpublished), stored in the same transaction
  end
  St->>DB: commit
  St-->>UC: WineRecord
  UC->>FI: publicUrl(sheet), when the wine has one
  UC-->>C: 200, the wine
```
