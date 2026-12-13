# Get an import

## What it does

The seller reads an import: whether it's running, done or failed, the draft wines it made, whole, and
why it failed. The import keeps the ids of the wines it made; the wines know nothing of it, so a wine
removed since is simply not there. Console asks when the stream says the import changed, and when it reconnects.

## Who

`cellar:imports:view`, held by `OWNER`.

## The endpoint

`GET /accounts/{accountId}/cellar/imports/{importId}`. It answers 200 with `ImportResponse`.

## The query

`GetImport.Query : Query<ImportView>, ForAccount`, with the account and the import. It calls
`ImportReader.get`, which reads the import, then its wines and their listings, in one read-only
transaction, and builds each `WineView` with its sheet's URL.

## Refusals

| Status | Code | When |
|---|---|---|
| 404 | `cellar.import.not_found` | No import with that id in the account, including one deleted 30 days after it finished |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Console
  participant D as Dispatcher
  participant UC as GetImport
  participant Rd as ImportReader
  participant WR as WineRepository
  participant L as ListingApi
  C->>D: GET .../cellar/imports/[importId], through ImportController
  D->>D: cellar:imports:view, Cellar on, never claimed
  D->>UC: execute(query)
  UC->>Rd: get(account, import), one read-only transaction
  alt no such import
    Rd-->>C: 404 cellar.import.not_found
  end
  Rd->>WR: findAll(account, the import's wine ids)
  Rd->>L: getAll(account, those ids)
  UC-->>C: 200, ImportResponse, with its wines
```
