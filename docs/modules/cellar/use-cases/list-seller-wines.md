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

With `Accept-Language`. It answers `PublicWineResponsePage`, with `Content-Language` and
`Vary: Accept-Language`.

## The query

`ListSellerWines.Query : Query<Page<PublicWineView>>`, with the address, the `PageRequest`, the
filters and the languages `Accept-Language` accepts, in its order. Like getting a seller, it isn't
`ForAccount`: `SellerReader.resolve` finds the account and checks Cellar is on. It then reads
`WineReader.page` in that account, with `WineQuery(status = PUBLISHED)`, and picks the language as
`application.md`'s views say: each text falls back to the account's main language, then to any language it has.

## Refusals

| Status | Code | When |
|---|---|---|
| 404 | `cellar.seller.not_found` | As getting a seller |
| 422 | `request.invalid`, field `after` or `limit` | As `patterns/paging.md` says |
