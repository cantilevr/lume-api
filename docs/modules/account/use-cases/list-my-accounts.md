# List my accounts

## What it does

A person lists the accounts they belong to, with each one's name, logo and products, a page at a time
(see `paging.md`).

## Who

`account:accounts:list-mine`, which every `PersonActor` holds among its own permissions, outside any
account.

## The endpoint

`GET /accounts`, with `?after=` and `?limit=`. Sorted by name; no other order, no filters, no total.
It answers a page whose items hold `id`, `name`, `logoUrl`, `products`, `permissions` and `version`, as
getting each account would.

## The query

`ListMyAccounts.Query : Query<Page<AccountView>>`. It isn't `ForAccount`, and as a query it's never
claimed.

```mermaid
classDiagram
  class ListMyAccounts {
    <<QueryUseCase>>
    +permission ACCOUNTS_LIST_MINE
    +execute(Query) Page~AccountView~
  }
  class ListMyAccounts_Query {
    +PageRequest page
  }
  ListMyAccounts ..> ListMyAccounts_Query
  ListMyAccounts --> AccountReader
  ListMyAccounts ..> AccountView : AccountView.from(account, logoUrl, permissions)
  ListMyAccounts --> AccountAccess
  ListMyAccounts --> LogoFiles
```

## Refusals

None of its own.

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Client
  participant Ctl as AccountController
  participant D as Dispatcher
  participant G as PermissionGate
  participant UC as ListMyAccounts
  participant Rd as AccountReader
  participant Id as IdentityApi
  participant LF as LogoFiles
  participant Ac as AccountAccess
  participant DB as Postgres
  C->>Ctl: GET /accounts, with the session
  Ctl->>D: ask(ListMyAccounts.Query)
  D->>G: allows(PersonActor, no account, account:accounts:list-mine)
  G-->>D: yes, one of the person's own
  D->>UC: execute(query), never claimed
  UC->>Rd: idsOf(person), outside any account
  Rd->>Id: accountsOf(person), reading the person's memberships
  Id-->>UC: the account ids
  loop each id
    UC->>Rd: get(account), its own read-only transaction in that account
    Rd->>DB: set app.account_id, find the account
    UC->>LF: publicUrl(its logo's key), if it has one
    UC->>Ac: permissionsOf(PersonActor, account)
    UC->>UC: AccountView.from(account, logoUrl, permissions)
  end
  UC->>UC: sort by name, and take the page after the cursor
  UC-->>D: the page
  D-->>Ctl: the page
  Ctl-->>C: 200
```

A person belongs to a handful of accounts, so they're read one by one, each in its own transaction as
tenancy requires, and paged after reading.
