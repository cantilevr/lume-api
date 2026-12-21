# Get a wine

## What it does

The seller reads one wine, draft or published, with everything the form shows and what it's
`missing`.

## Who

`cellar:wines:view`, held by `OWNER`; open to agents.

## The endpoint

`GET /accounts/{accountId}/cellar/wines/{wineId}`. It answers 200 with `WineResponse`.

## The tool

`cellar_get_wine`, `GetWineTool` (see `../mcp.md`). The account is the agent's own. It takes
`GetWineInput`, the wine's `wineId`, and answers as the endpoint does; a `wineId` that isn't a UUID
is malformed on it.

## The query

`GetWine.Query : Query<WineView>, ForAccount`, with the account and the wine. It calls
`WineReader.get`, which reads the wine and `ListingApi.get` in one read-only transaction.

## Refusals

| Status | Code | When |
|---|---|---|
| 404 | `cellar.wine.not_found` | No wine with that id in the account |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Console
  participant D as Dispatcher
  participant UC as GetWine
  participant Rd as WineReader
  participant LA as ListingApi
  participant FI as FileIntake
  C->>D: GET .../cellar/wines/[wineId], through WineController
  D->>D: cellar:wines:view, Cellar on, never claimed
  D->>UC: execute(query)
  UC->>Rd: get(account, wine), one read-only transaction
  alt no such wine
    Rd-->>C: 404 cellar.wine.not_found
  end
  Rd->>LA: get(account, wine)
  UC->>FI: publicUrl(sheet), when the wine has one
  UC->>UC: WineView.from(record, sheetUrl)
  UC-->>C: 200, the wine
```
