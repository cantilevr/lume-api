# List a seller's wines

## What it does

A buyer browses a seller's published wines on the shared link, a page at a time, in the list's order,
filtered by producer, region or grape. Each wine comes in one language.

## Who

`cellar:catalogue:list`, held by the anonymous actor.

## The endpoint

`GET /cellar/sellers/{address}/wines`

| Parameter | Rule |
|---|---|
| `after`, `limit` | As `patterns/paging.md` says; with `ids`, ignored |
| `producer`, `region`, `grape` | A value from the seller's filters, matched case and accents ignored |
| `ids` | Up to 50 wine ids, repeated (`?ids=a&ids=b`): only those wines, for the cart. A single value is split on commas, so `?ids=a,b` is two ids, as Spring binds a list; `?ids=` is none |

With `Accept-Language`. It answers `PublicWineResponsePage`, with `Content-Language` and
`Vary: Accept-Language`.

## The query

`ListSellerWines.Query : Query<InLanguage<Page<PublicWineView>>>`, with the address, the
`PageRequest`, the filters, the ids and the languages `Accept-Language` accepts, in its order. Like
getting a seller, it isn't `ForAccount`: `SellerReader.resolve` finds the account and checks Cellar is on. It
then reads `WineReader.page` in that account, with `WineQuery(status = PUBLISHED, ids)`, and picks the
language as `application.md`'s views say: the first of the account's languages the query accepts, else
its main one. Each text falls back to the account's other language, and a text in a language the
account removed never shows. It answers the page with that language, which the controller sends as
`Content-Language`, even on a page with no wine.

```mermaid
classDiagram
  class ListSellerWines {
    <<QueryUseCase>>
    +permission CATALOGUE_LIST
    +execute(Query) InLanguage~Page~PublicWineView~~
  }
  class ListSellerWines_Query {
    +String address
    +PageRequest page
    +String? producer
    +String? region
    +String? grape
    +Set~ListingId~? ids
    +List~Language~ accepted
  }
  ListSellerWines ..> ListSellerWines_Query
  ListSellerWines --> SellerReader : resolve
  ListSellerWines --> WineReader : page(account, request, WineQuery(status = PUBLISHED, ids))
  ListSellerWines ..> PublicWineView : TranslatedText.shownIn(language, languages)
```

## Refusals

| Status | Code | When |
|---|---|---|
| 404 | `cellar.seller.not_found` | As getting a seller |
| 422 | `request.invalid`, field `after` or `limit` | As `patterns/paging.md` says, without `ids` |
| 422 | `request.invalid`, field `ids`: `cellar.ids.too_many`, with `max` 50 | Over 50 ids |
| 400 | `request.malformed`, field `ids[i]`: `request.field.malformed` | An id that isn't a UUID |

- **`ids`** reads the cart's wines in one call, today's prices included. 50 is the list's own limit,
  not the cart's: a cart holds at most 20 lines, and adding a wine reads one more. A wine removed,
  unpublished or of another seller is left out, so the cart drops it; the ids combine with the filters
  like any other.
- **With `ids`, `after` and `limit` are ignored.** The answer holds every one of those wines, and
  `next` is `null`. They're still bound, so a `limit` that isn't a number is malformed, but they
  aren't checked as paging: `?ids=...&limit=999` or `&after=garbage` answers as if they were absent.
- **`?ids=` with no value asks for no wine,** so it answers none, `next` `null`, not the first page.
- **Each id is parsed on its own,** so one that isn't a UUID is malformed on `ids[i]`, every such
  one listed, before the count is checked.
- **The wines come in the list's order,** producer, region and vintage, not the order the ids were
  asked in.

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant L as lume-cellar
  participant C as SellerController
  participant D as Dispatcher
  participant UC as ListSellerWines
  participant SR as SellerReader
  participant A as AccountApi
  participant Rd as WineReader
  L->>C: GET /cellar/sellers/[address]/wines?producer=...&ids=..., Accept-Language
  alt an id that isn't a UUID
    C-->>L: 400 request.malformed, request.field.malformed on ids[i]
  else more than 50 ids
    C-->>L: 422 request.invalid on ids, cellar.ids.too_many, max 50
  end
  C->>D: the query, as the anonymous actor; with ids, after and limit not passed on
  D->>D: cellar:catalogue:list, held by everyone, and no product check without an account
  D->>UC: execute(query)
  UC->>SR: resolve(address)
  SR->>A: byAddress(address), outside any account, then get(account)
  alt no account, or Cellar off
    UC-->>L: 404 cellar.seller.not_found
  end
  UC->>UC: the first of the account's languages Accept-Language accepts, else the main one
  UC->>Rd: page(account, request, published, the filters and the ids), in that account
  UC-->>L: 200, a page of PublicWineView, Content-Language, Vary: Accept-Language; with ids, next null
```
