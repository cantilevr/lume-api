# List the sellers

## What it does

lume-cellar's sitemap index, `cellar.lumeserve.com/sitemap.xml`, points search engines at every
seller's own sitemap. This answers what it needs: the public address of every account with Cellar on.
The addresses are public already, on each seller's shared link.

## Who

`cellar:sellers:list`, held by the anonymous actor, and so by everyone.

## The endpoint

`GET /cellar/sellers`, with `?after=` and `?limit=`, up to 200 (see `platform/web/paging.md`). It
answers `PageResponse<String>`: the addresses, sorted, and `next`.

## The query

`ListSellers.Query : Query<Page<String>>`, with the page request. It isn't `ForAccount`: it reads across
accounts through `AccountApi.addressesWith(CELLAR, page)`, which answers addresses only, never an
account's id.

```mermaid
classDiagram
  class ListSellers {
    <<QueryUseCase>>
    +permission SELLERS_LIST
    +execute(Query) Page~String~
  }
  class ListSellers_Query {
    +PageRequest page
  }
  ListSellers ..> ListSellers_Query
  ListSellers ..> AccountApi : addressesWith(CELLAR, page)
```

- A seller with no published wine is listed too: its sitemap then lists its catalogue alone. Reading
  every account's wines to leave it out isn't worth it.

## Refusals

| Status | Code | When |
|---|---|---|
| 422 | `request.invalid`, field `after`: `paging.cursor.invalid` | A cursor this list didn't make |
| 422 | `request.invalid`, field `limit`: `paging.limit.invalid` | Under 1, or over 200 |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant L as lume-cellar
  participant D as Dispatcher
  participant UC as ListSellers
  participant A as AccountApi
  L->>D: GET /cellar/sellers?after=..., as the anonymous actor, through SellerController
  D->>D: cellar:sellers:list, held by everyone, and no product check without an account
  D->>UC: execute(query)
  UC->>A: addressesWith(CELLAR, page), across accounts
  UC-->>L: 200, the addresses and next
```
