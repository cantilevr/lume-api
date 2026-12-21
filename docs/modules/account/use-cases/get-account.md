# Get an account

## What it does

A member reads one account: its name, logo, WhatsApp, public address, products, languages and `version`, and what they may do in
it, as `permissions`.

## Who

`account:accounts:view`, held by `OWNER`; open to agents. Other roles come with the release that
adds team members.

## The endpoint

`GET /accounts/{accountId}`. It answers 200 with `id`, `name`, `logoUrl`, `whatsapp`, `address` (none until one is claimed), `products`,
`languages`, `permissions` and `version`. `permissions` are the caller's in this account, spelled out and limited to
the products that are on (see `AccountAccess` in `application.md`).

## The tool

`account_get_account`, in `AccountTools` (see `../mcp.md`). It takes nothing: the account is the
agent's own. It answers as the endpoint does, with `permissions` the agent's: those open to agents
that its person's role grants.

## The query

`GetAccount.Query : Query<AccountView>, ForAccount`. The permissions are the caller's, `CurrentCall`'s
actor.

```mermaid
classDiagram
  class GetAccount {
    <<QueryUseCase>>
    +permission ACCOUNTS_VIEW
    +execute(Query) AccountView
  }
  class GetAccount_Query {
    +AccountId account
  }
  GetAccount ..> GetAccount_Query
  GetAccount --> AccountReader
  GetAccount ..> AccountView : AccountView.from(account, logoUrl, permissions)
  GetAccount --> LogoFiles
  GetAccount --> AccountAccess
```

## Refusals

| Status | Code | When |
|---|---|---|
| 403 | From the machinery | The person isn't a member of the account |
| 403 | From the machinery | The person's role doesn't allow viewing it |
| 403 | From the machinery | An agent's person no longer holds `identity:agents:connect` in the account |
| 404 | `account.account.not_found` | No account with that id. Only reachable by an actor who passes the check without a membership, so a person always gets the 403 first and can't tell a missing account from one that isn't theirs |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Client
  participant Ctl as AccountController
  participant D as Dispatcher
  participant G as PermissionGate
  participant UC as GetAccount
  participant Rd as AccountReader
  participant TM as LumeTransactionManager
  participant Repo as AccountRepository
  participant LF as LogoFiles
  participant Ac as AccountAccess
  participant DB as Postgres
  C->>Ctl: GET /accounts/[accountId], with the session
  Ctl->>D: ask(GetAccount.Query)
  D->>G: allows(PersonActor, the account, account:accounts:view)
  G-->>D: yes, from the person's role in that account
  D->>UC: execute(query), never claimed
  UC->>Rd: get(account)
  Rd->>TM: open a read-only transaction, in that account
  TM->>DB: set app.account_id
  Rd->>Repo: find(account)
  alt no such account
    Rd-->>Ctl: NotFound, account.account.not_found
  end
  Rd-->>UC: the Account
  UC->>LF: publicUrl(the logo's key), if it has one
  UC->>Ac: permissionsOf(PersonActor, account)
  Ac->>G: granted(PersonActor, account)
  G-->>Ac: what the person's role grants there
  Ac-->>UC: those, without the products that are off
  UC->>UC: AccountView.from(account, logoUrl, permissions)
  UC-->>D: the view
  D-->>Ctl: the view
  Ctl-->>C: 200
```
