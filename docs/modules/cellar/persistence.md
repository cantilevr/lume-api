# cellar: persistence

The tables, their policies, and the repositories that read and write them.

## Tables

```mermaid
erDiagram
  WINE ||--o{ WINE_GRAPE : "made from"
  WINE {
    uuid account_id PK
    uuid id PK "the listing's id, no foreign key"
    text producer "or none"
    text region "or none"
    smallint vintage "or none"
    smallint alcohol "tenths, 0 to 250, or none"
    text sheet_key "the file's key in R2, or none"
    text status "DRAFT or PUBLISHED"
    timestamptz created_at
    bigint version
  }
  WINE_GRAPE {
    uuid account_id PK
    uuid id PK
    uuid wine_id FK
    smallint position "the seller's order"
    text grape "1 to 120 characters"
  }
  IMPORT {
    uuid account_id PK
    uuid id PK
    text_array file_keys "1 to 10"
    text status "RUNNING, DONE or FAILED"
    uuid_array wine_ids "the drafts it made"
    text failure "UNREADABLE, NO_WINES, TOO_MUCH or ALREADY_LISTED, or none"
    timestamptz started_at
    timestamptz finished_at "or none"
    bigint version
  }
```

| Table | Notes |
|---|---|
| `cellar.wine` | Its own `in_account`, written in its migration: the standard check, but an `@EveryAccount` transaction (`app.admin`) sees every account's published wines, never a draft, for List the sellers; its `with check` and two restrictive policies hold every write to the account (see `patterns/tenancy.md`). The standard history trigger. Check constraints for the alcohol's range, the vintage from 1800, and the status. An index on `(account_id, producer collate cellar.pt_primary nulls last, region collate cellar.pt_primary nulls last, vintage nulls last, id)`, `wine_list_order`, serves the list's order. An index on `(account_id, producer collate cellar.pt_primary, vintage)`, `wine_same`, serves `findSame` |
| `cellar.wine_grape` | Its primary key is `(account_id, id)`, `id` defaulting to `uuidv7()`, as every customer table's, which the history trigger needs. `(account_id, wine_id)` references the wine `on delete cascade`; `(account_id, wine_id, position)` is unique (`wine_grape_position_key`), `position` the grape's index in the wine's list, from 0; the grape is 1 to 120 characters; and `(account_id, wine_id, grape collate cellar.pt_primary)` is unique, as the index `wine_grape_grape_key`, whose violation is `cellar.grapes.duplicate` |
| `cellar.import` | The standard policy and history trigger. A check constraint keeps `finished_at` set exactly when the status isn't `RUNNING`. A unique index on `(account_id) where status = 'RUNNING'`, `import_running_key`, keeps one import running per account; its violation is `cellar.import.running` |

- `wine.id` is its listing's id. There's no foreign key, since it's another schema.
- **`cellar.pt_primary`** is a nondeterministic ICU collation, `pt-u-ks-level1`, created by `cellar`'s
  migration, as `account.pt_primary` is: text compares as Portuguese does, case and accents ignored.
  The list's order, the suggestions' prefix (`like 'tin%' collate cellar.pt_primary`, which Postgres
  allows from 18) and the grapes' uniqueness use it. After an ICU upgrade, the indexes using it are
  rebuilt and the collation marked current, as for `account.pt_primary`.
- **The wine list's order** is producer, region, vintage (oldest first) and id, all `cellar`'s own
  columns, since a wine's name is `listing`'s and `cellar` can't join another module's tables. A
  draft's empty producer, region or vintage sorts last, and the cursor carries it as `null` (see
  `platform/web/paging.md`). The public list is the same, over published wines, where the region and
  vintage can be empty.
- Suggestions and the public filters are `select distinct on` the value in `cellar.pt_primary` over
  the account's wines and their grapes, the public filters over published wines only, ordered by that
  value, then the newest `created_at`, then `id`. So they come in `cellar.pt_primary`'s order, and
  values the collation holds equal ("Douro", "douro") come once, as the spelling of the most recently
  created wine. The suggestions match the prefix with jOOQ's `startsWith`, which escapes `%`, `_` and
  the escape character before `like`. An account has hundreds of wines at most, so they need no index
  of their own.

## The repositories

```mermaid
classDiagram
  class WineRepository {
    <<interface>>
    +find(account, id) Wine?
    +findAll(account, ids) List~Wine~
    +lock(account, id) Wine?
    +page(account, request, query) Page~Wine~
    +count(account, query) Long
    +countPublished(account, ids) Long
    +insert(wine)
    +update(wine) Wine?
    +delete(account, id, version) Boolean
    +suggest(account, field, prefix) List~String~
    +filters(account) WineFilters
    +sheetKeys(account) Set~FileKey~
    +findSame(account, producer, vintage, except) List~ListingId~
    +producersAlike(account, producer, others) List~Int~
    +grapesAlike(account, grapes) Boolean
  }
  class ImportRepository {
    <<interface>>
    +find(account, id) Import?
    +lock(account, id) Import?
    +insert(import)
    +update(import) Boolean
    +runningFileKeys(account) Set~FileKey~
    +deleteFinishedBefore(account, cutoff) Int
    +runningSince(account, cutoff) List~Import~
  }
  class SellerRepository {
    <<interface>>
    +withPublished(accounts) Set~AccountId~
  }
  class JooqWineRepository
  class JooqImportRepository
  class JooqSellerRepository
  JooqWineRepository ..|> WineRepository
  JooqImportRepository ..|> ImportRepository
  JooqSellerRepository ..|> SellerRepository
```

`find`, `lock`, `page`, `count`, `countPublished`, `insert`, `update`, `delete`, `suggest`,
`filters`, `sheetKeys`, `findSame`, `producersAlike` and `grapesAlike` exist; the others come with
the use cases that need them.

- **Every read and delete takes the account** and filters by it, as well as being held to it by the
  policies (see `patterns/tenancy.md`, whose Konsist rule checks it); `insert` and `update` take it
  on the `Wine` or `Import` they write. The jobs' reads take it too, since they go account by
  account. `suggest` and `filters` filter `cellar.wine_grape` by it as well, for grapes.
- `insert(wine)` writes the wine, then its grapes, each with `position` its index in the list.
- `find(account, id)` and `lock(account, id)` read the wine.
- `find` and `page` read each wine with its grapes, in `position` order, `page` in the same query as
  its wines. `lock` reads it after selecting its row `for update`. `page` and `count` take a
  `WineQuery`, its status, its whole producer, region or grape, compared in `cellar.pt_primary`, and
  its ids. With ids, `page` reads every one of those wines, in the list's order, past the cursor and
  the limit, and answers no next page. `findAll(account, ids)` reads the account's wines with those
  ids, with their grapes, in the list's order, for an import's wines: 200 at most.
- `countPublished(account, ids)` counts the account's published wines among `ids`, any number of
  them, for the count before a language's removal; no ids count 0.
- **`SellerRepository.withPublished(accounts)`** is the one read in `cellar` that doesn't take the
  account, in a port of its own so that exception stands apart:
  which of `accounts` have a published wine, in one `select distinct account_id` over `cellar.wine`,
  filtered by status itself as well as by the policy. Only an `@EveryAccount` transaction can run it
  (see `cellar.wine` above); the Konsist rule names it, in `cellar`, as its one exception.
- **`findSame`, `producersAlike` and `grapesAlike`** serve the duplicate check (see `application.md`);
  `patterns/modules.md` names `findSame` as the write path's one lookup by criteria. Their lock isn't
  the repository's: `SameWines` takes `platform`'s `TransactionLocks.lock(LockSpace.WINE_IDENTITY,
  account)` before calling them.
  - `findSame(account, producer, vintage, except)` answers the ids of the account's wines whose
    producer equals it in `cellar.pt_primary` and whose vintage is the same, `is not distinct from`, so
    two without one match; `except`, when given, is left out. In the list's order. The names are
    `listing`'s, so `SameWines` compares them after (`WineIdentity`). The producer and vintage are taken
    as `findSame` matched them, so where the collation and the domain's `folded()` disagree, such as
    "ss" and "ß", the collation's word decides.
  - `producersAlike(account, producer, others)` answers the places in `others` of the producers equal
    to `producer` in `cellar.pt_primary`, in order, in one query over the values sent (`select
    position from unnest(?) with ordinality`), reading no table: the wines earlier in an Add wines
    call aren't written yet, so `findSame` can't see them. It takes the account as every port method
    does, though it reads none of its rows.
  - `grapesAlike(account, grapes)` answers whether two of the grapes are equal in `cellar.pt_primary`,
    comparing them in one query over the values sent (`select count(distinct g collate
    cellar.pt_primary) from unnest(?) g`), reading no table: what `wine_grape_grape_key` would refuse,
    checked before anything is written, for Add wines. It takes the account as every port method does,
    though it reads none of its rows.
- `ImportRepository.insert` turns a violation of `import_running_key` into `cellar.import.running`.
- `update(wine)` matches the version and raises it, `update ... returning`, answering the wine as
  stored, or none, writing nothing, when it moved on. The store calls it whenever the wine or its
  listing changed, since the wine's version guards its listing; it holds the wine's lock, so none
  there is a bug. It rewrites the wine's grapes only when they differ from the stored rows, deleting
  the old rows and inserting the new, so the `position` constraint never holds two rows at once.
- **`insert` and `update` refuse a violation of `wine_grape_grape_key`** with
  `Refused(cellar.grapes.duplicate)`, no field, the `DuplicateKeyException` its cause; any other
  violation is rethrown. The repository knows nothing of the request, so it can't name the field.
  The domain's `Grapes` catches the same grape twice on the field `grapes` first; the index catches
  only what the collation holds equal and `String.folded()` doesn't, such as "ß" and "ss". The
  constraint is told with `platform`'s `DuplicateKeyException.violates`.
- `delete(account, id, version)` deletes the wine where its version matches, answering false when it
  doesn't. Its grapes go by the cascade. The store holds the wine's lock, so false there is a bug.
- `sheetKeys(account)` answers every wine's sheet in the account, each once. With `runningFileKeys`,
  they are the files under `cellar`'s prefix in use, for the daily sweep: a finished import's files
  are swept the next day, since the seller's files aren't kept once they're read.
- `deleteFinishedBefore(account, cutoff)` deletes the account's imports that finished before the
  cutoff, for the daily cleanup. Its rows keep the keys of files already swept, which point at
  nothing. `runningSince(account, cutoff)` answers the account's imports started before the cutoff
  and still running, for failing them.
