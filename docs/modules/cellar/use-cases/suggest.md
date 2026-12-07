# Suggest producers, regions and grapes

## What it does

As the seller types a producer, a region or a grape, Console offers what the account has typed
before, so each is written the same way every time.

## Who

`cellar:wines:list`, held by `OWNER`: it reads what listing the wines already shows.

## The endpoint

`GET /accounts/{accountId}/cellar/suggestions?field=grape&prefix=tin`

| Parameter | Rule |
|---|---|
| `field` | `producer`, `region` or `grape` |
| `prefix` | What's typed so far. A blank prefix, or one over 120 characters, answers no values |

It answers `{"values": [...]}`: at most 10 distinct values that start with the prefix, case and
accents ignored, from every wine of the account, draft or published, in `cellar.pt_primary`'s order.

## The query

`Suggest.Query : Query<List<String>>, ForAccount`, with the account, the field and the prefix. It
calls `WineReader.suggest`.

## Refusals

| Status | Code | When |
|---|---|---|
| 400 | `request.malformed`, field `field`: `request.field.malformed` | Not one of the three, or left out |
