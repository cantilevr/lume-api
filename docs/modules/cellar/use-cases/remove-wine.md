# Remove a wine

## What it does

The seller removes a wine, draft or published, with its listing, offers and texts. Its photo and sheet
are left for the daily sweeps.

## Who

`cellar:wines:remove`, held by `OWNER`; open to agents.

## The endpoint

`DELETE /accounts/{accountId}/cellar/wines/{wineId}?version=7`, with `Idempotency-Key`. It answers 204.

## The tool

`cellar_remove_wine`, `RemoveWineTool` (see `../mcp.md`). The account is the agent's own. It takes
`WineVersionInput`, the wine's `wineId` and the `version` it read, and answers `NoOutput`, `{}`, as
the endpoint answers 204, its refusals as tool errors with the same codes. It's marked destructive,
so a client asks the person first, and idempotent: a repeat of a removal that landed finds the wine
gone, `cellar.wine.not_found`, and removes nothing more. Since a wine never in the account is refused
the same, its description tells the agent to look for the wine before telling the person it's gone.

## The command

`RemoveWine.Command : Command<Unit>, ForAccount`.

```mermaid
classDiagram
  class RemoveWine {
    <<CommandUseCase>>
    +permission WINES_REMOVE
    +execute(Command) Unit
  }
  class RemoveWine_Command {
    +AccountId account
    +ListingId wine
    +Long version
  }
  RemoveWine ..> RemoveWine_Command
  RemoveWine --> WineStore
```

It publishes `WineRemoved`, which reaches the account's streams.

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
  participant UC as RemoveWine
  participant St as WineStore
  participant Repo as WineRepository
  participant LA as ListingApi
  participant P as EventPublisher
  participant DB as Postgres
  C->>D: DELETE .../cellar/wines/[wineId]?version=7, through WineController
  D->>D: cellar:wines:remove, Cellar on, claim under the account
  D->>UC: execute(command)
  UC->>St: remove(account, wine, version)
  St->>Repo: lock(account, wine), held until the transaction ends, compare versions
  St->>Repo: delete(account, wine, version), its grapes by the cascade
  St->>LA: remove(account, wine)
  LA->>DB: the listing, its offers and texts
  St->>P: publish(WineRemoved), stored in the same transaction
  St->>DB: commit
  D-->>C: 204
```
