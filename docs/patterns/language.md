# Language

Which language a person gets, and how a restaurant's own content is translated.

## People

- The API answers with codes, never sentences; the apps translate them (see `requests.md`).
- Each person has a language, Portuguese or English, Portuguese by default. An app that switches
  language saves it on the person, and the emails the API sends follow it. An invite is in Portuguese
  unless the admin client sends another language.

## Content

```mermaid
erDiagram
  DISH ||--|| TEXT : "name_text_id"
  DISH ||--|| TEXT : "description_text_id"
  TEXT ||--o{ TRANSLATION : "one per language"
  DISH {
    uuid id PK
    uuid account_id
    uuid name_text_id FK
    uuid description_text_id FK
  }
  TEXT {
    uuid id PK
    uuid account_id
  }
  TRANSLATION {
    uuid id PK
    uuid account_id
    uuid text_id FK
    text language
    text value
  }
```

A dish, from Menu, as the example of an owner.

- A translated field holds a `..._text_id`. Each module has two tables:

  | Table | Holds |
  |---|---|
  | `text` | `id`, `account_id` |
  | `translation` | `id`, `account_id`, `text_id`, `language`, `value`; `(account_id, text_id, language)` is unique |

- Deleting what owns texts deletes them and their translations, in the same transaction.
- **An account's languages** are one or two of Portuguese and English, in its order, the first its
  main one: `Languages`, in `shared`, set by an owner in Console's Settings, Portuguese alone until
  then. Most accounts have one, so the apps show a language switch only when there are two.
- A translation's language must be one of the account's languages. The module that writes texts is
  given them by its caller and checks it in the domain; there is no foreign key to `account`.
- A missing translation falls back to the account's other language, when it has two. A text with none
  in the account's languages shows nothing: a translation in a removed language never shows.
- Removing a language from the account keeps its translations, hidden: the apps don't show them, a
  change to a text keeps them, and adding the language back shows them again. `account` publishes
  `LanguagesChanged`, naming the languages removed, so a product whose text must show, such as a
  published wine's name, deals with what's left without one.
