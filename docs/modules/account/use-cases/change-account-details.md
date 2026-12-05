# Change the account's details

## What it does

A member changes the account's name, its WhatsApp contact, or both. A field left out keeps its value;
WhatsApp can be cleared with `null` (see Changes in `requests.md`).

## Who

`account:details:change`, held by `OWNER`.

## The endpoint

`PATCH /accounts/{accountId}`

| Request field | Type | Rule |
|---|---|---|
| `version` | Number | Required: the version the client saw |
| `name` | Text | 1 to 80 characters, trimmed. Can't be cleared |
| `whatsapp` | Text, or `null` | In international form, such as `+351912345678`; spaces are removed first; `null` removes it |

It answers 200 with the account, the same view as getting it.

## The command

`ChangeAccountDetails.Command : Command<AccountView>, ForAccount`.

```mermaid
classDiagram
  class ChangeAccountDetails {
    <<CommandUseCase>>
    +permission DETAILS_CHANGE
    +execute(Command) AccountView
  }
  class ChangeAccountDetails_Command {
    +AccountId account
    +Long version
    +Change~AccountName~ name
    +Change~PhoneNumber?~ whatsapp
  }
  ChangeAccountDetails ..> ChangeAccountDetails_Command
  ChangeAccountDetails --> AccountStore
  ChangeAccountDetails ..> AccountView : AccountView.from(account, logoUrl, permissions)
  ChangeAccountDetails --> AccountAccess
  ChangeAccountDetails --> LogoFiles
```

## Refusals

| Status | Code | When |
|---|---|---|
| 422 | `request.invalid`, field `name`: `account.name.too_long` | Over 80 characters |
| 422 | `request.invalid`, field `name`: `account.name.required` | `null` |
| 422 | `request.invalid`, field `name`: `account.name.required` | Blank |
| 422 | `request.invalid`, field `whatsapp`: `account.whatsapp.invalid` | Not in international form |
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
  participant UC as ChangeAccountDetails
  participant St as AccountStore
  participant TM as LumeTransactionManager
  participant Repo as AccountRepository
  participant LF as LogoFiles
  participant Ac as AccountAccess
  participant DB as Postgres
  C->>Ctl: PATCH /accounts/[accountId], with Idempotency-Key
  Ctl->>Ctl: Fields builds the Change fields, collecting refusals
  Ctl->>D: send(ChangeAccountDetails.Command)
  D->>G: allows(PersonActor, the account, account:details:change)
  G-->>D: yes
  D->>DB: claim the command, under the account
  D->>UC: execute(command)
  UC->>St: changeDetails(account, version, name, whatsapp)
  St->>TM: open the transaction, in that account
  TM->>DB: set app.account_id
  St->>DB: CommandWrites sets app.command_id, marks the row written
  St->>Repo: find(account)
  alt no such account
    St-->>Ctl: NotFound, and the transaction rolls back
  else another version
    St-->>Ctl: Conflict, conflict.stale, and the transaction rolls back
  end
  St->>St: resolve each Change, then account.changeDetails(name, whatsapp)
  opt it changed something
    St->>Repo: update(account), where the version matches, raising it
    Repo->>DB: the trigger records the row before and after
  end
  St->>DB: commit
  St-->>UC: the Account
  UC->>LF: publicUrl(the logo's key), if it has one
  UC->>Ac: permissionsOf(PersonActor, account)
  UC->>UC: AccountView.from(account, logoUrl, permissions)
  UC-->>D: the view
  D->>DB: store the result, marked done
  D-->>Ctl: the view
  Ctl-->>C: 200
```
