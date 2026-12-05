# account: persistence

The tables, their policies, and the repository that reads and writes them.

## Tables

```mermaid
erDiagram
  ACCOUNT ||--o{ ACCOUNT_PRODUCT : "has on"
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
```

| Table | Notes |
|---|---|
| `account.account` | Its own `id` is the account, so it has no `account_id` column. It's on the list of tables without `account_id`, and its migration writes its policies: reading rows whose `id` is `app.account_id`, or every row for `app.admin`, checked first in a `CASE`; inserting, updating and deleting only the row whose `id` is `app.account_id`. The migration also attaches the history trigger, which takes the account from `current_account()`. An index on `(name collate account.pt_primary, id)` serves the list of every account |
| `account.account_product` | One row per product on, deleted when the product is turned off. Its primary key is `(account_id, id)`, its `id` defaulting to `uuidv7()`, and `account_id` references `account.account`. `(account_id, product)` is unique, and a check constraint lists the product modules' keys; a test checks they're `Module`'s products. The history trigger is the standard one. Its own migration enables row-level security and writes its `in_account`, read across every account with the account's: its `using` lets every row through for `app.admin`, checked first in a `CASE`, and is otherwise the standard one; its `with check` is the standard one. Two restrictive policies hold update and delete to the standard check too, so no write reads `app.admin` |

- `account.pt_primary` is a nondeterministic ICU collation, `pt-u-ks-level1`, created by the account
  migration: names compare as Portuguese does, case and accents ignored. Spaces and hyphens count,
  unlike in `ListMyAccounts`' Java collator (see `use-cases/list-accounts.md`).
- The order of an ICU collation comes from the ICU library Postgres is built with. After an upgrade that
  changes it, Postgres warns of a collation version mismatch: `account_by_name` is rebuilt with
  `reindex index account.account_by_name` and the collation marked current with
  `alter collation account.pt_primary refresh version`, or the list's pages may skip or repeat an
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
    +insert(account)
    +update(account, now) Boolean
  }
  class JooqAccountRepository
  JooqAccountRepository ..|> AccountRepository
```

- `AccountRepository` is the port, in `application/port/`; `JooqAccountRepository` implements it with
  the classes jOOQ generates from the `account` schema.
- `find` reads the account and its products. `lock` reads them too, after selecting the account's row
  `for update`, held until the transaction ends: every writer of an account's products loads it with
  `lock`, so two of them wait for each other instead of turning the same product on twice. `ids` reads every account's id, ordered by id, for the
  account directory.
- `page(request)` reads a page of every account in one query, sorted by name in `account.pt_primary`
  and then id: where `(name, id)` is after the cursor's, `limit` plus one rows, each with its
  products as an array from a sub-select. It decodes the cursor (sort `name`, no filters, one sort
  value) and builds `next` from the last account's name and id. Only an `@EveryAccount` transaction
  sees every account. `count()` counts every account.
- `insert` writes the account and its product rows, each turned on when the account opened.
- `update(account, now)` writes only what changed. The account's row is written only when its name,
  logo or WhatsApp changed, where the version matches, raising it; it answers false, writing nothing,
  when the version moved on, even when the row already holds the same details. Product rows are
  inserted for the account's `turnedOn`, turned on at `now`, and deleted for its `turnedOff`:
  only what this account turned on or off since it was loaded, so a product another writer turned on
  in between is kept. Turning a product on or off doesn't raise the account's version: it states a
  fact, and a details change started before it shouldn't be refused as stale.
