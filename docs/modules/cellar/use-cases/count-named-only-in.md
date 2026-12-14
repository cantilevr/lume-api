# Count the wines named only in a language

## What it does

Before an owner removes a language, Console says how many published wines go back to drafts: those
whose name is only in that language, the wines [Unpublish the unnamed wines](unpublish-unnamed.md)
would unpublish if it were removed. Console asks only about a language the account has.

## Who

`cellar:wines:list`, held by `OWNER`: it reads what the wine list shows.

## The endpoint

`GET /accounts/{accountId}/cellar/named-only-in?language=en`

| Parameter | Rule |
|---|---|
| `language` | `pt` or `en`, as written; required |

It answers `NamedOnlyInResponse`, `{"total": 3}`, a `Long`, named and typed as a page's total
(`patterns/paging.md`): how many of the account's published wines have their name only in that
language. Drafts aren't counted, nor wines also named in another language.

## The query

`CountNamedOnlyIn.Query : Query<Long>, ForAccount`, with the account and a `Language`, never
claimed. It calls `WineReader.countNamedOnlyIn`, one read-only transaction: the ids from
`ListingApi.nameOnlyIn(account, [language])`, then `WineRepository.countPublished(account, ids)`,
its own method rather than `count(account, WineQuery)`, since `WineQuery`'s ids are a cart's, 50 at
most, and a removal may name any number of wines.

```mermaid
classDiagram
  class WineController {
    +GET /accounts/[accountId]/cellar/named-only-in
  }
  class NamedOnlyInResponse {
    +Long total
  }
  class LanguageEditor {
    <<PropertyEditor>>
    +setAsText(text)  request.field.malformed
  }
  class CountNamedOnlyIn {
    <<QueryUseCase>>
    +permission WINES_LIST
    +execute(Query) Long
  }
  class CountNamedOnlyIn_Query {
    <<ForAccount>>
    +AccountId account
    +Language language
  }
  class WineReader {
    <<ReadOnly>>
    +countNamedOnlyIn(@InAccount account, language) Long
  }
  class WineRepository {
    +countPublished(account, ids) Long
  }
  WineController ..> CountNamedOnlyIn_Query
  WineController ..> NamedOnlyInResponse
  WineController ..> LanguageEditor : @InitBinder
  CountNamedOnlyIn ..> CountNamedOnlyIn_Query
  CountNamedOnlyIn --> WineReader
  WineReader ..> ListingApi : nameOnlyIn
  WineReader --> WineRepository
```

## Refusals

| Status | Code | When |
|---|---|---|
| 400 | `request.malformed`, field `language`: `request.field.malformed` | Not `pt` or `en` as written: `EN` is malformed too; or left out |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Console
  participant D as Dispatcher
  participant UC as CountNamedOnlyIn
  participant Rd as WineReader
  participant LA as ListingApi
  participant Repo as WineRepository
  C->>D: GET /accounts/[accountId]/cellar/named-only-in?language=en, through WineController
  D->>D: cellar:wines:list, Cellar on, never claimed
  D->>UC: execute(query)
  UC->>Rd: countNamedOnlyIn(account, en)
  Rd->>LA: nameOnlyIn(account, [en]), in one read-only transaction
  Rd->>Repo: countPublished(account, those ids)
  UC-->>C: 200, total
```

- The count is read before the removal, so a wine published, renamed or unpublished between the two
  is counted as it was then.
