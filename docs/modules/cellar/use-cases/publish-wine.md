# Publish a wine

## What it does

The seller publishes a draft, so it shows on the shared link. Only a complete wine is published:
a producer, the alcohol, a name and at least one offer. The region, grapes and vintage may stay
empty. Publishing a
published wine changes nothing.

## Who

`cellar:wines:publish`, held by `OWNER`; open to agents.

## The endpoint

`PUT /accounts/{accountId}/cellar/wines/{wineId}/published`, with `Idempotency-Key`, and
`{"version": 7}`. It answers 200 with the wine.

## The tool

`cellar_publish_wine`, `PublishWineTool` (see `../mcp.md`). The account is the agent's own. It takes
`WineVersionInput`, the wine's `wineId` and the `version` it read, and answers as the endpoint does,
its refusals as tool errors with the same codes. It's marked idempotent: a repeat of a publishing
that landed carries a stale version, and is refused `conflict.stale`, changing nothing; publishing a
published wine at its version changes nothing.

## The command

`PublishWine.Command : Command<WineView>, ForAccount`.

```mermaid
classDiagram
  class PublishWine {
    <<CommandUseCase>>
    +permission WINES_PUBLISH
    +execute(Command) WineView
  }
  class PublishWine_Command {
    +AccountId account
    +ListingId wine
    +Long version
  }
  PublishWine ..> PublishWine_Command
  PublishWine --> WineStore
  PublishWine --> FileIntake : publicUrl, for the sheet
```

## Refusals

| Status | Code | When |
|---|---|---|
| 422 | `cellar.wine.incomplete`, with `missing` | Something required is missing |
| 409 | `conflict.stale` | The wine changed since that version |
| 404 | `cellar.wine.not_found` | No wine with that id in the account |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Console
  participant D as Dispatcher
  participant UC as PublishWine
  participant St as WineStore
  participant LA as ListingApi
  participant Repo as WineRepository
  participant P as EventPublisher
  participant FI as FileIntake
  C->>D: PUT .../wines/[wineId]/published, through WineController
  D->>D: cellar:wines:publish, Cellar on, claim under the account
  D->>UC: execute(command)
  UC->>St: publish(account, wine, version)
  St->>Repo: lock(account, wine), compare versions
  St->>LA: get(account, wine)
  St->>St: wine.publish(WineListing from the listing)
  alt incomplete
    St-->>D: cellar.wine.incomplete, with missing
  end
  opt it changed
    St->>Repo: update(wine), raising the version
    St->>P: publish(WinePublished), stored in the same transaction
  end
  St-->>UC: WineRecord
  UC->>FI: publicUrl(sheet), when the wine has one
  UC-->>C: 200, the wine
```
