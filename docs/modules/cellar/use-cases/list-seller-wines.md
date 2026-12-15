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
| `after`, `limit` | As `patterns/paging.md` says |
| `producer`, `region`, `grape` | A value from the seller's filters, matched case and accents ignored |
| `ids` | Up to 50 wine ids, repeated (`?ids=a&ids=b`): only those wines, for the cart |

With `Accept-Language`. It answers `PublicWineResponsePage`, with `Content-Language` and
`Vary: Accept-Language`.

## The query

`ListSellerWines.Query : Query<Page<PublicWineView>>`, with the address, the `PageRequest`, the
filters and the languages `Accept-Language` accepts, in its order. Like getting a seller, it isn't
`ForAccount`: `SellerReader.resolve` finds the account and checks Cellar is on. It then reads
`WineReader.page` in that account, with `WineQuery(status = PUBLISHED, ids)`, and picks the language as
`application.md`'s views say: each text falls back to the account's other language, and a text in a
language the account removed never shows.

## Refusals

| Status | Code | When |
|---|---|---|
| 404 | `cellar.seller.not_found` | As getting a seller |
| 422 | `request.invalid`, field `after` or `limit` | As `patterns/paging.md` says |
| 422 | `request.invalid`, field `ids`: `cellar.ids.too_many`, with `max` 50 | Over 50 ids |
| 400 | `request.malformed`, field `ids[i]`: `request.field.malformed` | An id that isn't a UUID |

- **`ids`** comes with the Cart milestone, with its refusals `cellar.ids.too_many` and the malformed
  id; the Shared catalogue milestone builds the rest.
- **`ids`** reads the cart's wines in one call, today's prices included. 50 is the cart's own limit
  of lines, and the default page, so a whole cart comes in one page. A wine removed, unpublished or of
  another seller is left out, so the cart drops it; the ids combine with the filters like any other.
