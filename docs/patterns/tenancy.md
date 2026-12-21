# Tenancy

How one customer's data is kept from another's: which tables carry the account, and how Postgres
holds every query to it.

## Tables

- Every table a customer owns carries `account_id`, `NOT NULL`, child tables included. A table that
  belongs to a venue also carries `venue_id`.
- Foreign keys between them include `account_id`, so a row can never point to another account's row.
- Indexes start with `account_id`.
- Unique constraints include `account_id`, unless something is deliberately unique across lume, such
  as an account's public address, a command's id, the client's key (see
  `modules/platform/command/command-log.md`), or an agent's connection's id, which the token lookup
  reads outside any account.
- A product's data stays while the account is open, even when the product is turned off, and comes
  back when it's turned on again. It's deleted with the account.

## Row-level security

- Every query is held to one account by a policy on its table, as well as by its own filter. So
  every repository port method, in every module but `account` and `identity`, whose tables and reads
  go across accounts on purpose, takes the account: an `AccountId`, or a type that declares a
  property of type `AccountId`, such as `Wine` or `Listing`. A job's reads take it too, since jobs
  go account by account. A Konsist rule checks it, naming the one exception below, `cellar`'s
  `SellerRepository.withPublished`, a port of its own, since `WineRepository` is at detekt's size
  limit.
- At the start of each transaction, the machinery sets `app.account_id` to the account the service
  is acting on, with `set_config(..., true)`, so the setting ends with the transaction. A service
  that acts on an account takes it as an argument, so which account a transaction serves is visible
  in the call; for a request, it's the account in the path. A transaction sees one account's rows.
- A transaction outside any account is marked `@OutsideAccount` on the method, and the hook marks it
  so in Postgres.
- A transaction that reads the accounts across every account, the `account` table,
  `account_product` and `account_language`, or Cellar's published wines, is marked `@EveryAccount`:
  the hook marks it outside any account and also sets `app.admin` (see below).
- Policies compare with `current_account()`, a function from `platform`'s migrations. It raises an
  error when the transaction is outside any account, and when the setting was never set at all, with
  a different message for each. Reading a customer table where no account applies is always a bug,
  and is loud, never an empty result.

## Database roles

| Role | Is | Policies |
|---|---|---|
| `lume_owner` | Owns the schemas and tables. Flyway runs as it, with its own credentials, when the API starts | Skipped, as for any owner. No request runs as it |
| `lume_app` | What every request and job runs as | Applied |

- `platform`'s `afterMigrate.sql` grants `lume_app`, in each schema, `USAGE` on the schema; `SELECT`, `INSERT`,
  `UPDATE` and `DELETE` on its tables; `USAGE` on its sequences; and `EXECUTE` on its functions.
  Nothing else from our grants: it can't change a table's shape, and it can't read the schema's
  Flyway history. It can't change or delete `platform.command_change`, the history (see
  `commands.md`), except through `platform.erase_changes`, which deletes only the history of rows a
  retention command has deleted (see `modules/platform/persistence/persistence.md`). Postgres's default right to create temporary tables, which last one connection
  and see nothing else, stays.
- Nothing bypasses the policies. Admin use cases follow the same one-account rule. Jobs that span
  accounts go account by account, each in its own transaction.
- The one exception is reading across every account what a public index or the admin needs: the
  admin's list of every account, the account directory jobs go through, and List the sellers, which
  answers the addresses of the accounts with a published wine for lume-cellar's sitemap. Only an
  `@EveryAccount` transaction sets `app.admin`, and only four tables' read policies read it:
  `account`, `account_product`, the products each account has on, which the admin's list shows, and
  `account_language`, the account's languages, which every account read holds, letting every row
  through; and `cellar.wine`, letting through only published wines, which every seller's public page
  shows already, never a draft. Each policy checks it first, written as a `CASE`, so
  `current_account()` is never reached there. No write policy reads it, so such a transaction can
  read every account and write none. No other table knows the setting, so cleanups still go account
  by account, and a wine's grapes or its listing can't be read this way. A table joins this list
  only by a decision of its own, for what it lets through and why.

## Migrations

- Each module migrates its own schema with its own Flyway run and its own history table, from
  `internal/adapter/persistence/migration/` in its resources. Versions are plain numbers per module:
  `V1__create_account.sql`.
- `platform` migrates first, since it holds the command log, the history trigger's function and the
  policy helpers. The modules follow in any order, since none references another's tables.
- The locations come from the `Module` enum, for the API and for jOOQ's code generation alike: only
  the modules that exist, so a product listed ahead of its module has none.

## Policies

- One `afterMigrate.sql`, `platform`'s, in `platform/persistence/callback/`, runs after every
  schema's migrations, over that schema: every Flyway run lists its location beside the schema's
  own. It gives every table with an `account_id` row-level security and the standard policy,
  `in_account`, for every command, where it doesn't have it yet:
  `account_id = (select platform.current_account())`, written as a sub-select so Postgres calls the
  function once per query, not once per row. In the same pass it attaches the history trigger,
  `record_change`, to every such table but `platform.command` and `platform.command_change`, and
  but partitions, which take it from their parent, where it isn't attached yet (see `commands.md`).
  A test fails on a table with `account_id` that lacks it. A module has no `afterMigrate.sql` of its own.
- `afterMigrate.sql` runs in one transaction that first takes a Postgres advisory lock
  (`pg_advisory_xact_lock`), so two runs at once, from instances or test contexts starting together,
  wait for each other instead of granting over each other.
- A customer table without `account_id`, which is only `account.account`, has its policies and the
  history trigger written in its own migration.
- A table with `account_id` may write its own `in_account` in its migration, to be read across
  every account: its `using` is the standard check inside a `CASE` that first lets through, for
  `app.admin`, every row or only those it names; its `with check` is the standard one; and two
  restrictive policies hold update and delete to the standard check, so no write reads `app.admin`.
  The migration enables row-level security itself, since `afterMigrate.sql` does it only for a table
  it gives `in_account`. Only `account.account_product` and `account.account_language`, every row,
  and `cellar.wine`, its published wines (`status = 'PUBLISHED'`), do this.
- Any other permissive policy on a table with `account_id` is `FOR SELECT` only. Postgres lets a row through
  when any one policy for that command does, so such a policy can widen what is read, never what is
  written: writes are held to the account by `in_account` alone.
- A table that needs another policy, such as `account`, writes it in its own migration.
  `account.account` has a `FOR SELECT` policy reading `app.admin` first, and insert, update and delete
  policies held to `id = (select platform.current_account())`. `account.account_product` and
  `account.account_language` write their own `in_account`, as above.
- `membership`, `connection` and `public_address` are read across accounts. `public_address` is
  how a public page finds its account, read only through `account`'s `byAddress`; its migration
  gives it `across_accounts` as `identity`'s gives `membership`.
- `membership` is read across accounts: it's `identity`'s access-control data, read across accounts
  by nature and only by `identity`, whose queries filter it themselves. Beside `in_account`,
  `identity`'s own migration gives it `across_accounts`, `for select using (true)`. Reads see every
  row; writes stay in the account. `platform` never names it: the exception is written where the
  table is. For the same reason it has an index on `person_id` alone, the one index that doesn't
  start with `account_id`: `identity` reads a person's memberships across their accounts.
- `connection`, an agent's connection, is read across accounts the same way, with its own
  `across_accounts`: the filter and the token endpoint read it by id before the actor is known,
  through `findAcrossAccounts` only, and every other read filters by its account itself. Its id is
  unique across lume, as above.
- Views are created with `security_invoker`, and functions never use `SECURITY DEFINER`, so neither
  runs past the policies: a function run as the owner sees every account's rows, and resolves any
  name it leaves unqualified through a path the caller can put temporary tables in front of. The
  one exception is `platform.erase_changes`, the only way to delete change rows, which filters by
  the account itself and fixes its path (see `modules/platform/persistence/persistence.md`,
  Erasing history). There are no materialized views: one is filled as its owner, past every
  policy, and holds every account's rows.
- A test against the migrated database fails when:
  - a table with `account_id` lacks `in_account` for every command, standard or read across every
    account as above, has another permissive policy that isn't `FOR SELECT`, or allows an empty
    `account_id`;
  - an `in_account` read across every account lacks the two restrictive policies holding update and
    delete to the account;
  - a table without `account_id` is missing from the list of tables that belong to no account, such
    as `person` and `session`;
  - a view lacks `security_invoker`, a materialized view exists, or a function other than
    `platform.erase_changes` uses `SECURITY DEFINER`.

## Products

- A use case in a product's module runs only for an account with that product on, checked by the
  machinery from the permission's module, through `ProductGate`, an interface in `platform` that
  `account` implements.
- A request is refused with a 403 and `product.off`. A use case started by a listener is
  skipped quietly. A job's command isn't checked: a product's job picks its accounts itself, the
  accounts with that product on (`AccountDirectory.openAccountsWith`), or every open account
  (`openAccounts`) for keeping data tidy whatever the product's state, such as `cellar`'s sweeps.
- A product's use case that names no account, such as a public page found by its address, isn't
  checked by the machinery; the use case checks the product itself.
- The base modules belong to no product, and always run.
- A closed account refuses everything but the export and reopening (see `retention.md`).
