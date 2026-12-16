# List the sellers

## What it does

lume-cellar's sitemap index, `cellar.lumeserve.com/sitemap.xml`, points search engines at every
seller's own sitemap. This answers what it needs: the public address of every account with Cellar on
and at least one published wine. Those sellers' pages are public already; an account still filling
in its catalogue, with nothing published, isn't listed.

## Who

`cellar:sellers:list`, held by the anonymous actor, and so by everyone.

## The endpoint

`GET /cellar/sellers`, with `?after=` and `?limit=`, up to 200 (see `platform/web/paging.md`). It
answers `PageResponse<String>`: the addresses, sorted, and `next`.

## The query

`ListSellers.Query : Query<Page<String>>`, with the page request. It isn't `ForAccount`, so the
dispatcher makes no product check: `addressesWith(CELLAR, ...)` only answers accounts with Cellar on.
It reads a page across accounts through `AccountApi.addressesWith(CELLAR, page)`, keeps those
`WineReader.withPublished` names, and answers their addresses, never an account's id, with the
account page's `next`. A page can hold fewer than `limit`, or none, and still have a `next`: the
client reads on until `next` is empty.

Both reads are `@EveryAccount`, each in its own read-only transaction, which sets `app.admin`:
`account_product`'s policy lets every row through, and `cellar.wine`'s only published wines, so
the read can't see a draft or write anything (see `patterns/tenancy.md`). The cursor is
`addressesWith`'s: sorted by address, filtered by the product, so one from another list or another
product's is `paging.cursor.invalid`.

```mermaid
classDiagram
  class SellerController {
    +GET /cellar/sellers
  }
  class ListSellers {
    <<QueryUseCase>>
    +permission SELLERS_LIST
    +execute(Query) Page~String~
  }
  class ListSellers_Query {
    +PageRequest page
  }
  class CellarPermissions {
    SELLERS_LIST  anonymous
  }
  class AccountApi {
    +addressesWith(product, page) Page~AccountAddress~
  }
  class AccountAddress {
    +AccountId account
    +String address
  }
  class AccountReader {
    +addressesWith(product, request) Page~AccountAddress~ @EveryAccount
  }
  class WineReader {
    +withPublished(accounts) Set~AccountId~ @EveryAccount
  }
  SellerController ..> ListSellers_Query
  ListSellers ..> ListSellers_Query
  ListSellers ..> AccountApi : addressesWith(CELLAR, page)
  ListSellers --> WineReader : withPublished(accounts)
  AccountApi ..> AccountAddress
  AccountApi ..> AccountReader : addressesWith, through AccountApiImpl
```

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
  participant Rd as WineReader
  L->>D: GET /cellar/sellers?after=..., as the anonymous actor, through SellerController
  D->>D: cellar:sellers:list, held by everyone, and no product check without an account
  D->>UC: execute(query)
  UC->>A: addressesWith(CELLAR, page), @EveryAccount: public_address joined to account_product
  UC->>Rd: withPublished(the page's accounts), @EveryAccount: their published wines only
  UC-->>L: 200, StringPage: the addresses of those with a published wine, and next
```
