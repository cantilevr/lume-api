# List every account

## What it does

lume lists every account, with its owners' emails, its products and when it was opened, a page at a
time (see `paging.md`).

## Who

`account:accounts:list`, held only by the `AdminActor`.

## The endpoint

`GET /admin/accounts`, with `?after=`, `?limit=` and `?count=true`. Sorted by name; no other order, no
filters. It answers a page whose items hold `id`, `name`, `owners` (their emails, sorted), `products`
and `openedAt`, and `total` when asked.

Names compare as Portuguese does, with case and accents ignored, in Postgres: by
`account.pt_primary`, an ICU collation for `pt` at primary strength, and then by id (see
`persistence.md`). This isn't quite `GET /accounts`' order, which Java's collator sorts: ICU counts
spaces and hyphens, word by word ("Casa Zé" before "Casadinha"), where Java ignores them, and sorts
`Ø` and `Đ` as `o` and `d`, where Java puts them after `z`. The two lists are different screens, so
the difference is accepted.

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
  AccountReader ..> IdentityApi : ownersOf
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
  UC->>Rd: page(request), across every account
  Rd->>TM: open a read-only transaction, @EveryAccount
  TM->>DB: set app.account_id to outside, and app.admin, so account, account_product and account_language show every row
  Rd->>Repo: page(request)
  Repo->>DB: accounts with their products and languages, where (name, id) after the cursor, limit plus one
  opt count=true
    Rd->>Repo: count()
  end
  Rd-->>UC: the page of accounts, with next if there's more
  UC->>Rd: ownersOf(the page's accounts)
  Rd->>TM: open a read-only transaction, @OutsideAccount
  Rd->>Id: ownersOf(accounts)
  Id->>DB: the owners' emails of those accounts, in one query
  Rd-->>UC: each account's owners
  UC-->>D: the page
  D-->>Ctl: the page
  Ctl-->>C: 200
```

- Fetching one more row than the limit tells whether there's a next page without a second query.
- The page is one query: each account's products and languages come with it, each as an array from
  a sub-select, the languages by position.
- The owners are read in a second transaction, outside any account: an `@OutsideAccount` method
  can't join an `@EveryAccount` transaction (see `platform/command/command-log.md`). An owner added
  between the two reads may show; that's accepted.
