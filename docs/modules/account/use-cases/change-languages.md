# Change the languages

## What it does

An owner sets the languages the account's content is written in, such as its wines' names and tasting
notes: Portuguese, English, or both, and which comes first, the main one. The apps show a language
switch only when there are two. Removing a language keeps its translations, hidden; adding it back
shows them again (see `patterns/language.md`). A change publishes `LanguagesChanged`, which reaches
the account's streams and `cellar`, which unpublishes the wines a removed language leaves without a
name.

## Who

`account:languages:change`, held by `OWNER`.

## The endpoint

`PUT /accounts/{accountId}/languages`, with `Idempotency-Key`.

| Request field | Type | Rule |
|---|---|---|
| `version` | Number | Required: the version the client saw |
| `languages` | List of text | One or two of `pt` and `en`, each once, the main one first |

It answers 200 with the account, the same view as getting it, with `languages`.

## The command

`ChangeLanguages.Command : Command<AccountView>, ForAccount`.

```mermaid
classDiagram
  class ChangeLanguages {
    <<CommandUseCase>>
    +permission LANGUAGES_CHANGE
    +execute(Command) AccountView
  }
  class ChangeLanguages_Command {
    +AccountId account
    +Long version
    +Languages languages
  }
  ChangeLanguages ..> ChangeLanguages_Command
  ChangeLanguages --> AccountStore
  ChangeLanguages ..> AccountView : AccountView.from(account, logoUrl, permissions)
  ChangeLanguages --> AccountAccess
  ChangeLanguages --> LogoFiles
```

## Refusals

| Status | Code | When |
|---|---|---|
| 422 | `request.invalid`, field `languages`: `languages.required` | An empty list |
| 422 | `request.invalid`, field `languages`: `languages.duplicate` | A language twice |
| 422 | `request.invalid`, field `languages[i]`: `language.invalid` | Not `pt` or `en` |
| 409 | `conflict.stale` | The account changed since that version |
| 404 | `account.account.not_found` | Only reachable by an actor who passes the check without a membership |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Console
  participant D as Dispatcher
  participant UC as ChangeLanguages
  participant St as AccountStore
  participant Repo as AccountRepository
  participant DB as Postgres
  C->>D: PUT /accounts/[accountId]/languages, through AccountController
  D->>D: account:languages:change, claim under the account
  D->>UC: execute(command)
  UC->>St: changeLanguages(account, version, languages)
  St->>Repo: find(account)
  alt no such account
    St-->>D: NotFound
  else another version
    St-->>D: Conflict, conflict.stale
  end
  St->>St: account.changeLanguages(languages)
  opt they changed
    St->>Repo: update(account), where the version matches, raising it
    St->>St: publish(LanguagesChanged, the languages removed), stored in the same transaction
  end
  St->>DB: commit
  UC-->>C: 200, the account
```
