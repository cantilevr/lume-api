# Modules

Every module of the API, and how they connect. Each module's own docs are in its directory.

| Module | Is |
|---|---|
| [shared](shared/README.md) | What every module uses and no module owns |
| [account](account/README.md) | A customer: its details and its products |
| `identity` | People, memberships, sign-in and permissions. Not yet written. Open for its design: how it reads by the person (`app.person_id`) inside a transaction another module opened |
| `notification` | The messages the API sends people. Not yet written |

## How they connect

```mermaid
flowchart BT
  shared["shared"]
  identity["identity"]
  account["account"]
  notification["notification"]
  identity --> shared
  account --> shared
  notification --> shared
  account -- "IdentityApi: accountOwnedBy, inviteOwner, accountsOf, ownersOf" --> identity
  notification -- "AccountApi: get" --> account
  notification -- "IdentityApi: issueLink" --> identity
  identity -. "SignInLinkRequested" .-> notification
  identity -. "implements PermissionGate" .-> shared
  account -. "implements ProductGate, AccountDirectory" .-> shared
```

A solid arrow is a call through the module's `Api`, or a use of `shared`. A dotted arrow from a module
to `notification` is an event it publishes; to `shared`, an interface it implements. Dependencies go one
way: `notification` on `account` and `identity`, `account` on `identity`, and everything on `shared`.
`identity` and `notification` are drawn as far as `account`'s design already needs them.
