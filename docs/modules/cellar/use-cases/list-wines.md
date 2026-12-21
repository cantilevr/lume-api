# List the wines

## What it does

The seller reads their wines, drafts and published, a page at a time, sorted by producer, region,
vintage and id, case and accents ignored. Each comes whole, with its offers and what it's `missing`.

## Who

`cellar:wines:list`, held by `OWNER`; open to agents.

## The endpoint

`GET /accounts/{accountId}/cellar/wines`

| Parameter | Rule |
|---|---|
| `after`, `limit`, `count` | As `patterns/paging.md` says |
| `status` | `DRAFT` or `PUBLISHED`; both when left out |
| `producer`, `region`, `grape` | A whole value, case and accents ignored, in `cellar.pt_primary`; a wine matches `grape` when it's among its grapes. Trimmed, as stored values are; blank, as left out |

It answers `WineResponsePage`. No `?sort=`: the list has one order, producer, region, vintage and id,
empty values last.

## The tool

`cellar_list_wines`, `ListWinesTool` (see `../mcp.md`). The account is the agent's own. It takes
`ListWinesInput`: the filters under `filters`, which may be left out, and `after`, `limit` and
`count` beside them, with the rules above. So a bad status is malformed on `filters.status`. It
answers as the endpoint does.

## The query

`ListWines.Query : Query<Page<WineView>>, ForAccount`, with the account, the `PageRequest` and a
`WineQuery`, the filters, from `WineFiltersRequest`. The filters combine with "and", and the cursor
holds each as trimmed, so a cursor from other filters, `"douro"` for `"Douro"` included, is refused.
It calls `WineReader.page`, which, in one read-only transaction, reads the page in `cellar`, its
total with `WineRepository.count(account, query)` when `?count=true` asks for it, the listings in one
`ListingApi.getAll` and the account's languages. The use case then builds each `WineView` with its
sheet's URL.

## Refusals

| Status | Code | When |
|---|---|---|
| 400 | `request.malformed`, field `status`: `request.field.malformed` | Not `DRAFT` or `PUBLISHED` |
| 422 | `request.invalid`, field `after` or `limit` | As `patterns/paging.md` says; `after` too for a cursor from another status or other filters |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Console
  participant D as Dispatcher
  participant UC as ListWines
  participant Rd as WineReader
  participant Repo as WineRepository
  participant LA as ListingApi
  participant AA as AccountApi
  participant FI as FileIntake
  C->>D: GET .../cellar/wines?status=DRAFT&region=Douro, through WineController
  D->>D: cellar:wines:list, Cellar on, never claimed
  D->>UC: execute(query)
  UC->>Rd: page(account, request, filters)
  Rd->>Repo: page(account, request, filters), with the grapes
  opt ?count=true
    Rd->>Repo: count(account, filters)
  end
  Rd->>LA: getAll(account, the page's ids), in the same read-only transaction
  Rd->>AA: get(account), for its languages
  Rd-->>UC: Page of WineRecord
  UC->>FI: publicUrl(sheet), for each wine with one
  UC->>UC: WineView.from(record, sheetUrl), each
  UC-->>C: 200, the page
```
