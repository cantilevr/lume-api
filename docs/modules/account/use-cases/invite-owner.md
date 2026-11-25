# Invite the owner

## What it does

lume invites the owner of a customer. If the email owns no account yet, it creates
one with the given name, the person if they're new to lume, and their `OWNER` membership. Then it sends
them a link that signs them in. If the email already owns an account, it creates nothing, and sends a
new link that cancels the previous one: that's how an invite is resent.

## Who

`account:owners:invite`, held only by the `AdminActor`.

## The endpoint

`POST /admin/invites`

| Request field | Type | Rule |
|---|---|---|
| `email` | Text | Required; a valid email, trimmed and lowercased |
| `name` | Text | The account's name, 1 to 80 characters. Required when the email owns no account; ignored when it does |
| `language` | `pt` or `en` | The email's language, and the person's if they're new. Optional, Portuguese by default |

It answers 201, with the account's id and `created`, true or false.

## The command

`InviteOwner.Command : Command<Invited>`. It isn't `ForAccount`: it finds its account as it runs, so it
isn't claimed, and a retry runs it again (see `commands.md`).

`Invited` holds the account's id and `created`.

```mermaid
classDiagram
  class InviteOwner {
    <<CommandUseCase>>
    +permission OWNERS_INVITE
    +execute(Command) Invited
  }
  class InviteOwner_Command {
    +Email email
    +AccountName? name
    +Language language
  }
  InviteOwner ..> InviteOwner_Command
  class Invited {
    +AccountId account
    +Boolean created
  }
  InviteOwner ..> Invited
  InviteOwner --> AccountReader
  InviteOwner --> AccountStore
```

## Refusals

| Status | Code | When |
|---|---|---|
| 422 | `request.invalid`, field `email`: `email.invalid` | Not a valid address, or over 254 characters |
| 422 | `request.invalid`, field `name`: `account.name.too_long` | Over 80 characters |
| 422 | `request.invalid`, field `name`: `account.name.required` | The email owns no account, and no name was sent or it's blank. Raised by the use case, after the lookup |
| 422 | `request.invalid`, field `language`: `language.invalid` | Neither `pt` nor `en` |
| 409 | `account.invite.in_progress` | Another invite for the same email created its account while this one waited. The client retries, and the retry resends the link |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant CLI as Admin client
  participant Ctl as AdminAccountController
  participant D as Dispatcher
  participant G as PermissionGate
  participant UC as InviteOwner
  participant Rd as AccountReader
  participant St as AccountStore
  participant TM as LumeTransactionManager
  participant Id as IdentityApi
  participant Repo as AccountRepository
  participant DB as Postgres
  CLI->>Ctl: POST /admin/invites, with X-Api-Key
  Ctl->>Ctl: Fields builds Email, AccountName and Language, collecting refusals
  Ctl->>D: send(InviteOwner.Command)
  D->>G: allows(AdminActor, no account, account:owners:invite)
  G-->>D: yes
  D->>UC: execute(command), not claimed
  UC->>Rd: accountOwnedBy(email)
  Rd->>Id: accountOwnedBy(email)
  Id-->>UC: the account, or none
  alt none, and no name
    UC-->>Ctl: Invalid, field name: account.name.required
  end
  UC->>St: invite(the account or a new id, email, name, language)
  St->>TM: open the transaction, in that account
  TM->>DB: set app.account_id and app.command_id, log the command
  St->>DB: locks.lock(INVITE_EMAIL, email), held until commit
  St->>Id: accountOwnedBy(email), again
  alt it now owns an account this run didn't expect
    St-->>Ctl: Conflict, account.invite.in_progress, and the transaction rolls back
  end
  opt the account is new
    St->>Repo: insert(Account.open(id, name, now))
    Repo->>DB: insert the account, and the trigger records it
  end
  St->>Id: inviteOwner(account, email, language), joining the transaction
  Id->>DB: the person if new, their OWNER membership if missing, and SignInLinkRequested
  St->>DB: commit
  St-->>UC: Invited
  UC-->>D: Invited
  D-->>Ctl: Invited
  Ctl-->>CLI: 201, the account's id and created
```

After the commit, `notification` hears `SignInLinkRequested` and sends the email; that flow is in
`notification`'s docs.
