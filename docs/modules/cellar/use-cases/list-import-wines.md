# List an import's wines

## What it does

The seller reads the draft wines an import made, a page at a time, in the wine list's order. Console's
import page shows them once the import is done. The import keeps the ids of the wines it made; the
wines know nothing of it, so a wine removed since is simply not there.

## Who

`cellar:imports:view`, held by `OWNER`.

## The endpoint

`GET /accounts/{accountId}/cellar/imports/{importId}/wines`

| Parameter | Rule |
|---|---|
| `after`, `limit`, `count` | As `patterns/paging.md` says |

It answers `WineResponsePage`, as listing the wines does. A running or failed import has no wines, so
its page is empty.

## The query

`ListImportWines.Query : Query<Page<WineView>>, ForAccount`, with the account, the import and the
`PageRequest`. It calls `WineReader.importPage`, which reads the import's wine ids through
`ImportRepository`, then the page through `WineRepository.page` with `WineQuery(ids = those)`, and the
listings in one `ListingApi.getAll`, all in one read-only transaction.

```mermaid
classDiagram
  class ListImportWines {
    <<QueryUseCase>>
    +permission IMPORTS_VIEW
    +execute(Query) Page~WineView~
  }
  class ListImportWines_Query {
    +AccountId account
    +ImportId import
    +PageRequest request
  }
  ListImportWines ..> ListImportWines_Query
  ListImportWines --> WineReader : importPage
```

## Refusals

| Status | Code | When |
|---|---|---|
| 404 | `cellar.import.not_found` | No import with that id in the account |
| 400 | `request.malformed`, field `after` | A cursor that isn't this list's |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Console
  participant D as Dispatcher
  participant UC as ListImportWines
  participant Rd as WineReader
  participant IR as ImportRepository
  participant WR as WineRepository
  participant L as ListingApi
  C->>D: GET .../cellar/imports/[importId]/wines?limit=50&count=true, through ImportController
  D->>D: cellar:imports:view, Cellar on, never claimed
  D->>UC: execute(query)
  UC->>Rd: importPage(account, import, request), one read-only transaction
  Rd->>IR: find(import)
  alt no such import
    Rd-->>C: 404 cellar.import.not_found
  end
  Rd->>WR: page(request, WineQuery with the import's wine ids)
  Rd->>L: getAll(account, the page's ids)
  UC-->>C: 200, WineResponsePage
```
