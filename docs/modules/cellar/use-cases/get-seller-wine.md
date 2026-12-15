# Get a seller's wine

## What it does

A buyer opens one wine's page on the shared link, in one language, with its technical sheet to
download.

## Who

`cellar:catalogue:view`, held by the anonymous actor.

## The endpoint

`GET /cellar/sellers/{address}/wines/{wineId}`, with `Accept-Language`. It answers 200 with
`PublicWineResponse`, with `Content-Language` and `Vary: Accept-Language`.

## The query

`GetSellerWine.Query : Query<InLanguage<PublicWineView>>`, with the address, the wine and the languages accepted.
It resolves the seller as listing does, then reads `WineReader.published` in that account.

## Refusals

| Status | Code | When |
|---|---|---|
| 404 | `cellar.seller.not_found` | As getting a seller |
| 404 | `cellar.wine.not_found` | No wine with that id, or it's a draft |

## The flow

See "A buyer opens a wine on the shared link" in `application.md`.
