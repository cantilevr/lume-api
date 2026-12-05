# Change the logo

## What it does

A member sets the account's logo to a file they uploaded with a prepared URL. The API checks the file
itself, copies it to its final key and saves it. The old logo's file is left for the daily sweep (see
`files.md`).

## Who

`account:logo:change`, held by `OWNER`.

## The endpoint

`PUT /accounts/{accountId}/logo`

| Request field | Type | Rule |
|---|---|---|
| `version` | Number | Required: the version the client saw |
| `key` | Text | The pending key the upload was prepared with |

It answers 200 with the account, the same view as getting it.

## The command

`ChangeLogo.Command : Command<AccountView>, ForAccount`.

```mermaid
classDiagram
  class ChangeLogo {
    <<CommandUseCase>>
    +permission LOGO_CHANGE
    +execute(Command) AccountView
  }
  class ChangeLogo_Command {
    +AccountId account
    +Long version
    +FileKey pendingKey
  }
  ChangeLogo ..> ChangeLogo_Command
  ChangeLogo --> LogoFiles
  ChangeLogo --> AccountStore
  ChangeLogo ..> AccountView : AccountView.from(account, logoUrl, permissions)
  ChangeLogo --> AccountAccess
```

## Refusals

| Status | Code | When |
|---|---|---|
| 422 | `request.invalid`, field `key`: `account.logo.not_uploaded` | Nothing at that key |
| 422 | `request.invalid`, field `key`: `account.logo.not_uploaded` | The key isn't exactly `pending/accounts/<this account>/<uuid>` |
| 422 | `request.invalid`, field `key`: `account.logo.not_uploaded` | The file was replaced or deleted while it was checked |
| 422 | `request.invalid`, field `key`: `account.logo.wrong_type` | The file isn't really a PNG, JPEG or WebP, whatever was declared |
| 422 | `request.invalid`, field `key`: `account.logo.too_large` | Over 2 MB |
| 409 | `conflict.stale` | The account changed since that version |
| 404 | `account.account.not_found` | Only reachable by an actor who passes the check without a membership |
| 503 | `server.unavailable`, without `Retry-After` | R2 timed out, answered 5xx or couldn't be reached. The claim is released, so the client's retry with the same key runs the command again |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Client
  participant Ctl as AccountController
  participant D as Dispatcher
  participant G as PermissionGate
  participant UC as ChangeLogo
  participant LF as LogoFiles
  participant Ac as AccountAccess
  participant FS as FileStore
  participant St as AccountStore
  participant TM as LumeTransactionManager
  participant Repo as AccountRepository
  participant DB as Postgres
  C->>Ctl: PUT /accounts/[accountId]/logo, with Idempotency-Key
  Ctl->>D: send(ChangeLogo.Command)
  D->>G: allows(PersonActor, the account, account:logo:change)
  G-->>D: yes
  D->>DB: claim the command, under the account
  D->>UC: execute(command)
  UC->>LF: accept(account, pendingKey), outside any transaction
  LF->>LF: refuse a key that isn't exactly the account's pending prefix and a UUID
  LF->>FS: describe(pendingKey)
  FS-->>LF: its size and first bytes, or nothing
  LF->>LF: the logo's FileRules check the real type and size
  LF->>FS: copy that version to its final key, as its real type
  LF-->>UC: the final FileKey
  UC->>St: changeLogo(account, version, the final key)
  St->>TM: open the transaction, in that account
  TM->>DB: set app.account_id
  St->>DB: CommandWrites sets app.command_id, marks the row written
  St->>Repo: find(account), compare versions
  St->>St: account.changeLogo(key)
  St->>Repo: update(account), raising the version
  Repo->>DB: the trigger records the row before and after
  St->>DB: commit
  St-->>UC: the Account
  UC->>LF: publicUrl(the logo's key), if it has one
  UC->>Ac: permissionsOf(PersonActor, account)
  UC->>UC: AccountView.from(account, logoUrl, permissions)
  UC-->>D: the AccountView
  D->>DB: store the result, marked done
  D-->>Ctl: the view
  Ctl-->>C: 200
```

If R2 doesn't answer any of these calls, `R2FileStore` throws `Unavailable`, and the dispatcher
releases the claim and answers 503. Nothing was written.

If the transaction is refused after the copy, such as on `conflict.stale`, the copied file is left
unreferenced and the daily sweep deletes it.
