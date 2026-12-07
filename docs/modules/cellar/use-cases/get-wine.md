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
`WineReader.get`, which reads the wine and `CatalogueApi.get` in one read-only transaction.

## Refusals

| Status | Code | When |
|---|---|---|
| 404 | `cellar.wine.not_found` | No wine with that id in the account |
