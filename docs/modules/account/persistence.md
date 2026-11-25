# account: persistence

The tables, their policies, and the repository that reads and writes them.

## Tables

```mermaid
erDiagram
  ACCOUNT ||--o{ ACCOUNT_PRODUCT : "has on"
  ACCOUNT {
    uuid id PK
    text name "1 to 80 characters"
    text logo_key "the file's key in Spaces, or none"
    text whatsapp "international form, or none"
    timestamptz opened_at
    bigint version
  }
  ACCOUNT_PRODUCT {
    uuid id PK
    uuid account_id FK
    text product "a product module's key"
    timestamptz turned_on_at
  }
```

| Table | Notes |
|---|---|
| `account.account` | Its own `id` is the account, so it has no `account_id` column. It's on the list of tables without `account_id`, and has its own policy: rows whose `id` is `app.account_id`, or every row for `app.admin` |
| `account.account_product` | One row per product on, deleted when the product is turned off. `(account_id, product)` is unique, and a check constraint lists the product modules' keys. Its policy is the standard one |

- The logo is stored as its key, and its URL built from it, so moving the files behind another address
  rewrites no rows.

## The repository

```mermaid
classDiagram
  class AccountRepository {
    <<interface>>
    +find(id) Account?
    +page(request) Page~Account~
    +count() Long
    +insert(account)
    +update(account)
  }
  class JooqAccountRepository
  JooqAccountRepository ..|> AccountRepository
```

- `AccountRepository` is the port, in `application/port/`; `JooqAccountRepository` implements it with
  the classes jOOQ generates from the `account` schema.
- `insert` writes the account and its product rows. `update` writes only what changed: the account's
  row where the version matches, raising it, and the product rows inserted or deleted.
