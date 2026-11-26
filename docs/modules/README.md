# Modules

Every module of the API, and how they connect. Each module's own docs are in its directory.

| Module | Is |
|---|---|
| [shared](shared/README.md) | The values the modules share to talk about the business |
| [platform](platform/README.md) | The machinery every use case runs in |
| [account](account/README.md) | A customer: its details and its products |
| [identity](identity/README.md) | People, memberships, sign-in and permissions |
| [notification](notification/README.md) | The messages the API sends people |

## How they connect

```mermaid
flowchart BT
  shared["shared"]
  platform["platform"]
  identity["identity"]
  account["account"]
  notification["notification"]
  platform --> shared
  identity --> platform
  account --> platform
  notification --> platform
  account -- "IdentityApi: accountOwnedBy, inviteOwner, accountsOf, ownersOf" --> identity
  notification -- "AccountApi: get" --> account
  notification -- "IdentityApi: issueLink, person" --> identity
  identity -. "SignInLinkRequested" .-> notification
  identity -. "implements PermissionGate" .-> platform
  account -. "implements ProductGate, AccountDirectory" .-> platform
  account -- "PermissionGate: granted" --> platform
```

A solid arrow is a call through the module's `Api`, or a use of `platform`. A dotted arrow from a
module to `notification` is an event it publishes; to `platform`, an interface it implements.
Dependencies go one way: `notification` on `account` and `identity`, `account` on `identity`,
everything on `platform`, and `platform` and every module on `shared`. Only `platform`'s arrow to
`shared` is drawn, so the modules' arrows to it don't hide the rest.
`identity` and `notification` are drawn as far as `account`'s design already needs them.
