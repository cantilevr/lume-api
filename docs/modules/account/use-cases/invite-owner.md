# Invite the owner

## What it does

lume invites a customer's owner. If the email owns no account yet, it creates the account with its
name, the person with their name if they're new to lume, and their `OWNER` membership. It turns on the
products given, then sends the owner a link that signs them in. If the email already owns an account,
it creates nothing new: it turns on any products given that aren't on yet, and sends a new link that
cancels the previous one, which is how an invite is resent.

## Who

`account:owners:invite`, held only by the `AdminActor`.

## The endpoint

`POST /admin/invites`

```json
{
  "person": {"email": "ana@casa.pt", "name": "Ana Ferreira", "language": "pt"},
  "account": {"name": "Casa Ferreira", "products": ["cellar", "menu"]}
}
```

| Request field | Type | Rule |
|---|---|---|
| `person.email` | Text | Required; a valid email, trimmed and lowercased |
| `person.name` | Text | 1 to 80 characters, trimmed. Required when the person is new; ignored when they exist |
| `person.language` | `pt` or `en` | Optional, Portuguese by default |
| `account` | Object | Optional: left out, it's no name and no products, as a resend sends |
| `account.name` | Text | 1 to 80 characters, trimmed. Required when the email owns no account; ignored when it does |
| `account.products` | A list of product keys | Optional, empty by default. Products already on are left as they are |

A new email with neither name is refused with `account.name.required` first, and with
`identity.person.name.required` only on the next try: `identity` decides the second inside the
transaction. Only the admin client sees this, so it's accepted rather than collected into one answer.

A name that's sent is checked by its value type even where it's then ignored, so an existing person's
name over 80 characters is still refused. A name left out or blank counts as none. A language left
out is Portuguese; a blank one is refused as `language.invalid`.

It answers 201, with the account's id, `created`, and the products now on.

## The command

`InviteOwner.Command : Command<Invited>`. It isn't `ForAccount`: it finds its account as it runs, so it
isn't claimed, and a retry runs it again (see `commands.md`).

```mermaid
classDiagram
  class InviteOwner {
    <<CommandUseCase>>
    +permission OWNERS_INVITE
    +execute(Command) Invited
  }
  class InviteOwner_Command {
    +Email email
    +PersonName? ownerName
    +Language language
    +AccountName? accountName
    +Set~Module~ products
  }
  class Invited {
    +AccountId account
    +Boolean created
    +Set~Module~ products
  }
  InviteOwner ..> InviteOwner_Command
  InviteOwner ..> Invited
  InviteOwner --> AccountReader
  InviteOwner --> AccountStore
```

`PersonName` is the copy in `identity`'s front door, beside `IdentityApi` (see `modules.md`).

## Refusals

| Status | Code | When |
|---|---|---|
| 422 | `request.invalid`, field `person.email`: `email.invalid` | Not a valid address |
| 422 | `request.invalid`, field `person.email`: `email.required` | Blank |
| 422 | `request.invalid`, field `person.email`: `email.too_long` | Over 254 characters |
| 422 | `request.invalid`, field `person.name`: `identity.person.name.too_long` | Over 80 characters |
| 422 | `request.invalid`, field `person.name`: `identity.person.name.required` | The person is new, and no name was sent |
| 422 | `request.invalid`, field `person.name`: `identity.person.name.required` | The person is new, and the name is blank |
| 422 | `request.invalid`, field `person.language`: `language.invalid` | Neither `pt` nor `en`, blank included |
| 422 | `request.invalid`, field `account.name`: `account.name.too_long` | Over 80 characters |
| 422 | `request.invalid`, field `account.name`: `account.name.required` | The email owns no account, and no name was sent |
| 422 | `request.invalid`, field `account.name`: `account.name.required` | The email owns no account, and the name is blank |
| 422 | `request.invalid`, field `account.products[i]`: `account.product.required` | Blank |
| 422 | `request.invalid`, field `account.products[i]`: `account.product.invalid` | Not a product's key |
| 409 | `account.invite.in_progress` | Another invite for the same email created its account while this one waited. The client retries, and the retry resends the link |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Admin client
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
  C->>Ctl: POST /admin/invites, with Lume-Api-Key
  Ctl->>Ctl: Fields builds the value types, collecting refusals
  Ctl->>D: send(InviteOwner.Command)
  D->>G: allows(AdminActor, no account, account:owners:invite)
  G-->>D: yes
  D->>UC: execute(command), not claimed
  UC->>Rd: accountOwnedBy(email)
  Rd->>Id: accountOwnedBy(email)
  Id-->>UC: the account, or none
  alt none, and no account name
    UC-->>Ctl: Invalid, field account.name: account.name.required
  end
  UC->>St: invite(the account or a new id, the command)
  St->>TM: open the transaction, in that account
  TM->>DB: set app.account_id
  St->>DB: CommandWrites sets app.command_id, writes the row
  St->>DB: locks.lock(INVITE_EMAIL, email), held until commit
  St->>Id: accountOwnedBy(email), again
  alt it now owns an account this run didn't expect
    St-->>Ctl: Conflict, account.invite.in_progress, and the transaction rolls back
  end
  alt the account is new
    St->>St: Account.open(id, name, now)
  else it exists
    St->>Repo: lock(id): select the account's row for update, held until commit
  end
  St->>St: account.turnOn(each product)
  St->>Repo: insert the account, or update(account, now) when a product was turned on
  Repo->>DB: the account and its product rows, and the trigger records them
  St->>Id: inviteOwner(account, email, ownerName, language), joining the transaction
  Id->>DB: the person if new, their OWNER membership if missing, a requested invite link, and SignInLinkRequested
  St->>DB: commit
  St-->>UC: Invited
  UC-->>D: Invited
  D-->>Ctl: Invited
  Ctl-->>C: 201, the account's id, created, and its products
```

After the commit, `notification` hears `SignInLinkRequested` and sends the email; that flow is in
`notification`'s docs.
