# Modules

Every module of the API, and how they connect. Each module's own docs are in its directory.

| Module | Is |
|---|---|
| [shared](shared/README.md) | The values the modules share to talk about the business |
| [platform](platform/README.md) | The machinery every use case runs in |
| [account](account/README.md) | A customer: its details and its products |
| [identity](identity/README.md) | People, memberships, sign-in and permissions |
| [notification](notification/README.md) | The messages the API sends people |
| [listing](listing/README.md) | What an account sells: listings and their offers |
| [cellar](cellar/README.md) | The Cellar product: a seller's wines, the shared link and import |

## How they connect

```mermaid
flowchart BT
  shared["shared"]
  platform["platform"]
  identity["identity"]
  account["account"]
  notification["notification"]
  listing["listing"]
  cellar["cellar"]
  platform --> shared
  identity --> platform
  account --> platform
  notification --> platform
  account -- "IdentityApi: accountOwnedBy, inviteOwner, accountsOf, ownersOf" --> identity
  notification -- "AccountApi: get" --> account
  notification -- "IdentityApi: issueLink, person" --> identity
  identity -. "SignInLinkRequested" .-> notification
  identity -. "implements PermissionGate" .-> platform
  account -. "implements ProductGate, AccountDirectory; extends ToolDefinition" .-> platform
  account -- "PermissionGate: granted" --> platform
  listing --> platform
  cellar -- "ListingApi: create, check, change, changePhoto, removePhoto, remove, get, getAll, photoRules" --> listing
  cellar -- "AccountApi: byAddress, get, addressesWith" --> account
  cellar -. "extends ToolDefinition" .-> platform
```

A solid arrow is a call through the module's `Api`, or a use of `platform`. `ToolDefinition` is what
each of a module's tools for agents extends, which `platform`'s MCP server collects (see
`platform/mcp/mcp.md`); the agents' credentials are `identity`'s, through its security chains. A
dotted arrow from a module to `notification` is an event it publishes; to `platform`, an interface
it implements, or a class it extends. Dependencies go one way: `notification` on `account` and
`identity`, `account` on `identity`, everything on `platform`, and `platform` and every module on
`shared`. Only `platform`'s arrow to `shared` is drawn, so the modules' arrows to it don't hide the
rest. `identity` and `notification` are drawn as far as `account`'s design already needs them.
