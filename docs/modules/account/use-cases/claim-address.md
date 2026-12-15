# Claim the address

## What it does

An owner sets the account's public address, the name in its public links, such as
`cellar.lumeserve.com/quinta-x`. Claiming a new address frees the old one at once; links with the old
one stop working.

## Who

`account:address:claim`, held by `OWNER`.

## The endpoint

`PUT /accounts/{accountId}/address`, with `Idempotency-Key`.

| Request field | Type | Rule |
|---|---|---|
| `address` | Text | Trimmed and lowercased; 3 to 40 lowercase letters, digits and single hyphens, not starting or ending with one; not one of lume's own words (see `domain.md`) |

No `version`: claiming states a fact, whatever the account looked like. It answers 200 with the
account, the same view as getting it, with `address`.

## The command

`ClaimAddress.Command : Command<AccountView>, ForAccount`.

```mermaid
classDiagram
  class ClaimAddress {
    <<CommandUseCase>>
    +permission ADDRESS_CLAIM
    +execute(Command) AccountView
  }
  class ClaimAddress_Command {
    +AccountId account
    +PublicAddress address
  }
  ClaimAddress ..> ClaimAddress_Command
  ClaimAddress --> AccountStore
  ClaimAddress ..> AccountView : AccountView.from(account, logoUrl, permissions)
  ClaimAddress --> AccountAccess
  ClaimAddress --> LogoFiles
```

## Refusals

| Status | Code | When |
|---|---|---|
| 422 | `request.invalid`, field `address`: `account.address.invalid` | Not 3 to 40 of the allowed characters, or starting or ending with a hyphen |
| 422 | `request.invalid`, field `address`: `account.address.reserved` | One of lume's own words |
| 422 | `request.invalid`, field `address`: `account.address.taken` | Another account has it |
| 404 | `account.account.not_found` | Only reachable by an actor who passes the check without a membership |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Console
  participant D as Dispatcher
  participant UC as ClaimAddress
  participant St as AccountStore
  participant Repo as AccountRepository
  participant LF as LogoFiles
  participant Ac as AccountAccess
  participant DB as Postgres
  C->>D: PUT /accounts/[accountId]/address, through AccountController
  D->>D: account:address:claim, claim under the account
  D->>UC: execute(command)
  UC->>St: claimAddress(account, address)
  St->>Repo: lock(account), until the transaction ends
  St->>St: account.claimAddress(address)
  opt it changed
    St->>Repo: update(account): upsert public_address on account_id
    alt another account holds it
      DB-->>Repo: unique violation on public_address_address_key
      Repo-->>D: account.address.taken, on address, and the transaction rolls back
    end
  end
  St->>DB: commit
  St-->>UC: the Account
  UC->>LF: publicUrl(the logo's key), if it has one
  UC->>Ac: permissionsOf(PersonActor, account)
  UC-->>C: 200, AccountView.from(account, logoUrl, permissions)
```
