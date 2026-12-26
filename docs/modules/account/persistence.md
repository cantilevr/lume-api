# account: persistence

The tables, their policies, and the repository that reads and writes them.

## Tables

```mermaid
erDiagram
  ACCOUNT ||--o{ ACCOUNT_PRODUCT : "has on"
  ACCOUNT ||--o| PUBLIC_ADDRESS : "is reached at"
  ACCOUNT ||--|{ ACCOUNT_LANGUAGE : "is written in"
  ACCOUNT {
    uuid id PK
    text name "1 to 80 characters"
    text logo_key "the file's key in R2, or none"
    text whatsapp "international form, or none"
    timestamptz opened_at
    bigint version
  }
  ACCOUNT_PRODUCT {
    uuid account_id PK, FK
    uuid id PK
    text product "a product module's key"
    timestamptz turned_on_at
  }
  ACCOUNT_LANGUAGE {
    uuid account_id PK, FK
    uuid id PK
    text language "pt or en"
    smallint position "1, the main one, or 2"
  }
  PUBLIC_ADDRESS {
    uuid account_id PK, FK
    uuid id PK
    text address UK "unique across lume"
    timestamptz claimed_at
  }
```

| Table | Notes |
|---|---|
| `account.account` | Its own `id` is the account, so it has no `account_id` column. It's on the list of tables without `account_id`, and its migration writes its policies: reading rows whose `id` is `app.account_id`, or every row for `app.admin`, checked first in a `CASE`; inserting, updating and deleting only the row whose `id` is `app.account_id`. The migration also attaches the history trigger, which takes the account from `current_account()`. An index on `(name collate account.primary, id)` serves the list of every account |
| `account.account_product` | One row per product on, deleted when the product is turned off. Its primary key is `(account_id, id)`, its `id` defaulting to `uuidv7()`, and `account_id` references `account.account`. `(account_id, product)` is unique, and a check constraint lists the product modules' keys; a test checks they're `Module`'s products. The history trigger is the standard one. Its own migration enables row-level security and writes its `in_account`, read across every account with the account's: its `using` lets every row through for `app.admin`, checked first in a `CASE`, and is otherwise the standard one; its `with check` is the standard one. Two restrictive policies hold update and delete to the standard check too, so no write reads `app.admin` |
| `account.account_language` | One row per language the account is written in, its `position` 1 the main one, 2 the other. Its primary key is `(account_id, id)`, its `id` defaulting to `uuidv7()`, and `account_id` references `account.account`. A check constraint holds `language` to `pt` and `en`, and another `position` to 1 and 2; `(account_id, language)` and `(account_id, position)` are each unique, so no language is there twice and there's no third. That an account has a language at all, its position 1, is `Languages`' rule, not the database's: a table can't require rows of its own. Its migration gave every account opened before it Portuguese, at 1. Its policies and history trigger are `account_product`'s, since every read of an account, the admin's page of every account included, reads its languages |
| `account.public_address` | At most one row per account: `account_id` is unique, and claiming a new address updates the row, so the old address is free at once. Its primary key is `(account_id, id)`, `id` defaulting to `uuidv7()`, as every customer table's, which the history trigger needs. `account_id` references `account.account`, and `address` is unique across lume, a deliberate exception (see `patterns/tenancy.md`), as the constraint `public_address_address_key`, whose violation is `account.address.taken`. It has the standard policy, and `across_accounts`, `for select using (true)`, written in its migration, as `identity`'s `membership` has: every address can be read, by `byAddress` `@OutsideAccount`, and writes stay in the account. The history trigger is the standard one. It has no `version`: it's part of the account, written by `AccountRepository` |

- `account.primary` is a nondeterministic ICU collation, `und-u-ks-level1`, created by the account
  migration: names compare in Unicode's own order, no market's, case and accents ignored. Spaces and
  hyphens count, unlike in `ListMyAccounts`' Java collator (see `use-cases/list-accounts.md`).
- The order of an ICU collation comes from the ICU library Postgres is built with. After an upgrade that
  changes it, Postgres warns of a collation version mismatch: `account_by_name` is rebuilt with
  `reindex index account.account_by_name` and the collation marked current with
  `alter collation account.primary refresh version`, or the list's pages may skip or repeat an
  account.
- The logo is stored as its key, and its URL built from it, so moving the files behind another address
  rewrites no rows.

## The repository

```mermaid
classDiagram
  class AccountRepository {
    <<interface>>
    +find(id) Account?
    +lock(id) Account?
    +ids() List~AccountId~
    +page(request) Page~Account~
    +count() Long
    +findByAddress(address) AccountId?
    +addressesWith(product, request) Page~AccountAddress~
    +insert(account)
    +update(account, now) Boolean
  }
  class JooqAccountRepository
  JooqAccountRepository ..|> AccountRepository
```

- `AccountRepository` is the port, in `application/port/`; `JooqAccountRepository` implements it with
  the classes jOOQ generates from the `account` schema.
- `find` reads the account, its products, and its languages in their positions' order. `lock` reads them too, after selecting the account's row
  `for update`, held until the transaction ends: every writer of an account's products loads it with
  `lock`, so two of them wait for each other instead of turning the same product on twice, and so does
  claiming an address, so a details change in between waits instead of losing its version. `ids` reads every account's id, ordered by id, for the
  account directory.
- `page(request)` reads a page of every account in one query, sorted by name in `account.primary`
  and then id, through its `Keyset`: where `(name, id)` is after the cursor's, `limit` plus one rows, each with its
  products and its languages, by position, each as an array from a sub-select. It decodes the cursor (sort `name`, no filters, one sort
  value) and builds `next` from the last account's name and id. Only an `@EveryAccount` transaction
  sees every account. `count()` counts every account.
- `find`, `lock` and `page` read the account's address too. `findByAddress(address)` answers the
  account with that address, for `byAddress`.
- `addressesWith(product, request)` reads a page of `public_address` joined to `account_product` on
  the product, in one query, sorted by address then account through its `Keyset`: `limit` plus one
  rows. Its cursor's sort is `address`, its filter the product (`product`), with one sort value.
  Only an `@EveryAccount` transaction sees every account's products; `public_address` is read across
  accounts anyway. An address is lowercase ASCII, so its order needs no collation.
- `insert` writes the account, its address when it has one, claimed when the account opened, its product rows, each turned on when the account opened, and a language row for each of its languages, in their order from 1.
- `update(account, now)` writes only what changed. The account's row is written only when its name,
  logo, WhatsApp or languages changed, where the version matches, raising it, and its language rows
  are replaced when its languages changed; it answers false, writing nothing, when the version moved
  on, even when the row already holds the same details. Product rows are
  inserted for the account's `turnedOn`, turned on at `now`, and deleted for its `turnedOff`:
  only what this account turned on or off since it was loaded, so a product another writer turned on
  in between is kept. Turning a product on or off doesn't raise the account's version: it states a
  fact, and a details change started before it shouldn't be refused as stale.
- A claimed address is upserted on `account_id`, without the account's version: claiming states a
  fact, as turning a product on does.
