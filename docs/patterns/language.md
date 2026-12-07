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
- A translation's language must be one of the account's languages, set in its settings. That's checked in
  the domain when writing; there is no foreign key to `account`.
- A missing translation falls back to the account's main language, the first in its settings, then to
  any language the text has, so a text that exists always shows.
- Until accounts have language settings, which the Cellar release doesn't add, every account's
  languages are Portuguese, its main one, and English.
- Removing a language from the account keeps its translations, hidden; adding it back shows them
  again.
