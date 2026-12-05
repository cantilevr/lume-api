# Remove the logo

## What it does

A member removes the account's logo. Its file is left for the daily sweep (see `files.md`).
Removing a logo the account doesn't have changes nothing, and still succeeds, though a version that
moved on is still refused as stale.

## Who

`account:logo:remove`, held by `OWNER`.

## The endpoint

`DELETE /accounts/{accountId}/logo?version=7`, with the version in the query string (see
`requests.md`). It answers 200 with the account, the same view as getting it.

## The command

`RemoveLogo.Command : Command<AccountView>, ForAccount`.

```mermaid
classDiagram
  class RemoveLogo {
    <<CommandUseCase>>
    +permission LOGO_REMOVE
    +execute(Command) AccountView
  }
  class RemoveLogo_Command {
    +AccountId account
    +Long version
  }
  RemoveLogo ..> RemoveLogo_Command
  RemoveLogo --> AccountStore
  RemoveLogo ..> AccountView : AccountView.from(account, logoUrl, permissions)
  RemoveLogo --> AccountAccess
```

## Refusals

| Status | Code | When |
|---|---|---|
| 409 | `conflict.stale` | The account changed since that version |
| 404 | `account.account.not_found` | Only reachable by an actor who passes the check without a membership |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Client
  participant Ctl as AccountController
  participant D as Dispatcher
  participant G as PermissionGate
  participant UC as RemoveLogo
  participant Ac as AccountAccess
  participant St as AccountStore
  participant TM as LumeTransactionManager
  participant Repo as AccountRepository
  participant DB as Postgres
  C->>Ctl: DELETE /accounts/[accountId]/logo?version=7, with Idempotency-Key
  Ctl->>D: send(RemoveLogo.Command)
  D->>G: allows(PersonActor, the account, account:logo:remove)
  G-->>D: yes
  D->>DB: claim the command, under the account
  D->>UC: execute(command)
  UC->>St: removeLogo(account, version)
  St->>TM: open the transaction, in that account
  TM->>DB: set app.account_id
  St->>DB: CommandWrites sets app.command_id, marks the row written
  St->>Repo: find(account), compare versions
  St->>St: account.removeLogo()
  opt it had a logo
    St->>Repo: update(account), raising the version
    Repo->>DB: the trigger records the row before and after
  end
  St->>DB: commit
  St-->>UC: the Account
  UC->>Ac: permissionsOf(PersonActor, account)
  UC->>UC: AccountView.from(account, no logo, permissions)
  UC-->>D: the AccountView
  D->>DB: store the result, marked done
  D-->>Ctl: the view
  Ctl-->>C: 200
```
