# Get a wine

## What it does

The seller reads one wine, draft or published, with everything the form shows and what it's
`missing`.

## Who

`cellar:wines:view`, held by `OWNER`.

## The endpoint

`GET /accounts/{accountId}/cellar/wines/{wineId}`. It answers 200 with `WineResponse`.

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
