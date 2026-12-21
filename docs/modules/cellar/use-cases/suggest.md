# Suggest producers, regions and grapes

## What it does

As the seller types a producer, a region or a grape, Console offers what the account has typed
before, so each is written the same way every time.

## Who

`cellar:wines:list`, held by `OWNER`, open to agents: it reads what listing the wines already shows.

## The endpoint

`GET /accounts/{accountId}/cellar/suggestions?field=grape&prefix=tin`

| Parameter | Rule |
|---|---|
| `field` | `producer`, `region` or `grape` |
| `prefix` | What's typed so far, required, trimmed. A blank prefix, or one over 120 characters once trimmed, answers no values. `%`, `_` and `\` are matched as themselves |

It answers `{"values": [...]}`: at most 10 distinct values, one spelling each, that start with the prefix, case and
accents ignored, from every wine of the account, draft or published, in `cellar.pt_primary`'s order.

## The tool

`cellar_suggest`, `SuggestTool` (see `../mcp.md`). The account is the agent's own. It takes
`SuggestInput`, `field` and `prefix`, with the rules above, both required, and answers as the
endpoint does.

## The query

`Suggest.Query : Query<List<String>>, ForAccount`, with the account, a `SuggestionField` and the
prefix as sent. The use case trims the prefix and, unless it's blank or over 120 characters, calls
`WineReader.suggest`, which calls `WineRepository.suggest` in a read-only transaction. The
repository matches with jOOQ's `startsWith`, which escapes like's wildcards, and keeps the 10.

## Refusals

| Status | Code | When |
|---|---|---|
| 400 | `request.malformed`, field `field`: `request.field.malformed` | Not one of the three, as written: `PRODUCER` is malformed too; or left out |
| 400 | `request.malformed`, field `prefix`: `request.field.malformed` | Left out |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Console
  participant D as Dispatcher
  participant UC as Suggest
  participant Rd as WineReader
  participant Repo as WineRepository
  C->>D: GET .../cellar/suggestions?field=grape&prefix=tin, through WineController
  D->>D: cellar:wines:list, Cellar on, never claimed
  D->>UC: execute(query)
  UC->>UC: trim the prefix
  alt the prefix is blank or over 120 characters
    UC-->>C: 200, no values
  end
  UC->>Rd: suggest(account, field, prefix)
  Rd->>Repo: suggest(account, field, prefix), which escapes like's wildcards
  UC-->>C: 200, at most 10 values
```
