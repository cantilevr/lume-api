# listing: persistence

The tables, their policies, and the repository that reads and writes them.

## Tables

```mermaid
erDiagram
  LISTING ||--o{ OFFER : "sold as"
  LISTING |o--o| TEXT : "name_text_id"
  LISTING |o--o| TEXT : "description_text_id"
  OFFER |o--o| TEXT : "label_text_id"
  TEXT ||--o{ TRANSLATION : "one per language"
  LISTING {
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
    uuid listing_id FK
    smallint position "the seller's order, from 0"
    uuid label_text_id FK "or none"
    integer quantity_amount "or none"
    text quantity_unit "ML or G, or none"
    integer units "1 or more"
    bigint price_cents "above 0, VAT included"
    char3 price_currency "EUR"
  }
  TEXT {
    uuid account_id PK
    uuid id PK "the TranslatedText's id"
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
| `listing.listing` | The standard policy and history trigger. Its name and description reference their texts by `(account_id, ..._text_id)`, without a cascade, each with an index for it |
| `listing.offer` | `(account_id, listing_id)` references the listing `on delete cascade`; `(account_id, listing_id, position)` is unique (`offer_position_key`), `deferrable initially deferred`. `position` is the offer's index in the listing's list, from 0, never below. Its label references its text as the listing's name does. Check constraints: the quantity's amount and unit are both set or both empty (`offer_quantity_check`), the amount above 0, the unit `ML` or `G`, units 1 or more, the price above 0, the currency `EUR`. Two offers being the same is the domain's rule, not a constraint, since a label is a text's id |
| `listing.text`, `listing.translation` | As `patterns/language.md` says. A text's id is its `TranslatedText`'s; a translation's comes from `uuidv7()`. A translation references its text `on delete cascade`; `(account_id, text_id, language)` is unique |

- Every table has `account_id`, so `platform`'s `afterMigrate.sql` gives each the standard policy and
  the history trigger.
- **A translation's language** is `pt` or `en`, as `language`'s check says. Whether it's one of the
  account's is the domain's to check when writing (see `domain.md`); one in a language the account
  removed stays, hidden.
- The photo is stored as its key, and its URL built from it, like the logo.
- A text that's still used can't be deleted: the foreign keys to `text` have no cascade, so
  whatever deletes a listing or an offer deletes its texts after it.

## The repository

```mermaid
classDiagram
  class ListingRepository {
    <<interface>>
    +find(account, id) Listing?
    +findAll(account, ids) List~Listing~
    +insert(listing)
    +update(listing) Boolean
    +delete(listing)
    +photoKeys() Set~FileKey~
    +nameOnlyIn(languages) List~ListingId~
  }
  class JooqListingRepository
  JooqListingRepository ..|> ListingRepository
```

`find`, `findAll`, `insert`, `update`, `delete` and `photoKeys` exist; `nameOnlyIn` comes with the
languages' removal.

- `insert(listing)` writes each text and its translations, then the listing, then its offers, each
  after its label, with `position` its index in the list.

- `find` and `findAll` read the listings with their offers, in `position` order, and their texts with
  every translation: three queries, whatever the number of listings, each filtered by the account
  it's given as well as held to it by the policies. `findAll` answers in the order
  asked, and leaves out an id with no listing in the account; `ListingReader` decides what that means.
- `nameOnlyIn(languages)` answers the listings whose name has a translation in those languages and
  none in any other, one query over `translation`.
- `update(listing)` reads the stored listing and answers false, writing nothing, when its version
  moved on. Otherwise it compares with it: a new text is inserted before a row points at it, a text
  with the same id and other values has its translations rewritten, and a text set to none is
  deleted once no row points at it. The listing's row is updated once, with its texts' ids, raising
  the version where it still matches; a version that moved on in between fails loudly. The row's
  `photo_key` is written with it, so a photo set or cleared is saved. It writes the
  offers as a set: rows whose id is still there are updated only when the offer or its position
  changed, so the history records only what changed; new ids are inserted, missing ids deleted with
  their label's text, so an offer's id lasts as long as the offer. Every statement filters by the
  account as well as by its id. The `position` constraint is `deferrable initially deferred`, so offers can
  swap places within one update.
- `delete(listing)` deletes the listing, its offers through the cascade, then every text it owns (its
  name, description and every offer's label) in the same transaction.
- `photoKeys` answers every listing's photo in the account, each once, for the sweep. It takes no
  account: the policy holds it to the transaction's, as `ListingReader.photosInUse` sets it.
