# catalogue: persistence

The tables, their policies, and the repository that reads and writes them.

## Tables

```mermaid
erDiagram
  ITEM ||--o{ OFFER : "sold as"
  ITEM |o--o| TEXT : "name_text_id"
  ITEM |o--o| TEXT : "description_text_id"
  OFFER |o--o| TEXT : "label_text_id"
  TEXT ||--o{ TRANSLATION : "one per language"
  ITEM {
    uuid account_id PK
    uuid id PK
    uuid name_text_id FK "or none"
    uuid description_text_id FK "or none"
    text photo_key "the file's key in R2, or none"
    timestamptz created_at
    bigint version
  }
  OFFER {
    uuid account_id PK
    uuid id PK
    uuid item_id FK
    smallint position "the seller's order"
    uuid label_text_id FK "or none"
    integer quantity_amount "or none"
    text quantity_unit "ML or G, or none"
    integer units "1 or more"
    bigint price_cents "above 0, VAT included"
    char3 price_currency "EUR"
  }
  TEXT {
    uuid account_id PK
    uuid id PK
  }
  TRANSLATION {
    uuid account_id PK
    uuid id PK
    uuid text_id FK
    text language "pt or en"
    text value
  }
```

| Table | Notes |
|---|---|
| `catalogue.item` | The standard policy and history trigger |
| `catalogue.offer` | `(account_id, item_id)` references the item `on delete cascade`; `(account_id, item_id, position)` is unique, `deferrable initially deferred`. Check constraints: the quantity's amount and unit are both set or both empty, the amount above 0, units 1 or more, the price above 0. Two offers being the same is the domain's rule, not a constraint, since a label is a text's id |
| `catalogue.text`, `catalogue.translation` | As `patterns/language.md` says. A translation references its text `on delete cascade`; `(account_id, text_id, language)` is unique |

- Every table has `account_id`, so `platform`'s `afterMigrate.sql` gives each the standard policy and
  the history trigger.
- **The account's languages** are Portuguese and English, Portuguese first, until the release that
  brings an account's settings lets it choose. A translation's language is one of them, and a missing
  one falls back to Portuguese.
- The photo is stored as its key, and its URL built from it, like the logo.

## The repository

```mermaid
classDiagram
  class ItemRepository {
    <<interface>>
    +find(id) Item?
    +findAll(ids) List~Item~
    +insert(item)
    +update(item) Boolean
    +delete(id)
    +photoKeys() Set~FileKey~
  }
  class JooqItemRepository
  JooqItemRepository ..|> ItemRepository
```

- `find` and `findAll` read the items with their offers, in `position` order, and their texts with
  every translation.
- `update(item)` matches the version and raises it, answering false, writing nothing, when it moved
  on. It writes the offers as a set: rows whose id is still there are updated, new ids inserted,
  missing ids deleted with their label's text, so an offer's id lasts as long as the offer. The
  `position` constraint is `deferrable initially deferred`, so offers can swap places within one
  update. A text that changed has its translations rewritten; a text set to none is deleted.
- `delete(id)` deletes the item, its offers through the cascade, and every text it owns (its name,
  description and every offer's label) in the same transaction.
- `photoKeys` answers every item's photo in the account, for the sweep.
