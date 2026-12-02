# List every account

## What it does

lume lists every account, with its owners' emails, its products and when it was opened, a page at a
time (see `paging.md`).

## Who

`account:accounts:list`, held only by the `AdminActor`.

## The endpoint

`GET /admin/accounts`, with `?after=`, `?limit=` and `?count=true`. Sorted by name; no other order, no
filters. It answers a page whose items hold `id`, `name`, `owners` (their emails), `products` and
`openedAt`, and `total` when asked.

## The query

`ListAccounts.Query : Query<Page<AdminAccountView>>`. It isn't `ForAccount`: it's across accounts by
design, and as a query it's never claimed.

```mermaid
classDiagram
  class ListAccounts {
    <<QueryUseCase>>
    +permission ACCOUNTS_LIST
    +execute(Query) Page~AdminAccountView~
  }
  class ListAccounts_Query {
    +PageRequest page
  }
  ListAccounts ..> ListAccounts_Query
  ListAccounts --> AccountReader
  ListAccounts ..> AdminAccountView
```

## Refusals

None of its own; a bad cursor or limit is refused by the paging pattern.

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Admin client
  participant Ctl as AdminAccountController
  participant D as Dispatcher
  participant G as PermissionGate
  participant UC as ListAccounts
  participant Rd as AccountReader
  participant TM as LumeTransactionManager
  participant Repo as AccountRepository
  participant Id as IdentityApi
  participant DB as Postgres
  C->>Ctl: GET /admin/accounts, with after, limit, count
  Ctl->>D: ask(ListAccounts.Query)
  D->>G: allows(AdminActor, no account, account:accounts:list)
  G-->>D: yes
  D->>UC: execute(query), never claimed
  UC->>Rd: page(after, limit, count), across every account
  Rd->>TM: open a read-only transaction, @EveryAccount
  TM->>DB: set app.account_id to outside, and app.admin, so the account table shows every row
  Rd->>Repo: page by name after the cursor, and the total if asked
  Repo->>DB: where (name, id) after the cursor, limit plus one
  loop each account on the page
    Rd->>Id: ownersOf(account), in the same transaction
  end
  Rd-->>UC: the page, with next if there's more
  UC-->>D: the page
  D-->>Ctl: the page
  Ctl-->>C: 200
```

Fetching one more row than the limit tells whether there's a next page without a second query.
