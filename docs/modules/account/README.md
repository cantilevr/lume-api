# account

The template module. An account is a lume customer: its details, and which products it has on. lume
invites customers and turns products on through the admin endpoints. Legal entities, venues, settings,
the export and closing join it with their releases.

| Part | Holds |
|---|---|
| [Domain](domain.md) | The account and its value types |
| [Application](application.md) | The front door, the services, the port, views, permissions, errors and the `Api`'s implementation |
| [Web](web.md) | The controllers, and their requests and responses |
| [Tools](mcp.md) | Its tool for agents, `account_get_account` |
| [Persistence](persistence.md) | The tables, their policies and the repository |
| [Jobs](jobs.md) | The daily logo sweep |
| [Test fixtures](testing.md) | `anAccount()` |
| `use-cases/` | One file per use case: its command or query, permission, refusals and flow |

## Use cases

| Use case | Kind | Endpoint | Permission, held by |
|---|---|---|---|
| [Invite the owner](use-cases/invite-owner.md) | Command | `POST /admin/invites` | `account:owners:invite`, admin |
| [Turn a product on](use-cases/turn-product-on.md) | Command | `PUT /admin/accounts/{accountId}/products/{product}` | `account:products:turn-on`, admin |
| [Turn a product off](use-cases/turn-product-off.md) | Command | `DELETE /admin/accounts/{accountId}/products/{product}` | `account:products:turn-off`, admin |
| [List every account](use-cases/list-accounts.md) | Query | `GET /admin/accounts` | `account:accounts:list`, admin |
| [List my accounts](use-cases/list-my-accounts.md) | Query | `GET /accounts` | `account:accounts:list-mine`, every person |
| [Get an account](use-cases/get-account.md) | Query | `GET /accounts/{accountId}` | `account:accounts:view`, `OWNER` |
| [Change the details](use-cases/change-account-details.md) | Command | `PATCH /accounts/{accountId}` | `account:details:change`, `OWNER` |
| [Prepare a logo upload](use-cases/prepare-logo-upload.md) | Query | `POST /accounts/{accountId}/logo/upload` | `account:logo:upload`, `OWNER` |
| [Change the logo](use-cases/change-logo.md) | Command | `PUT /accounts/{accountId}/logo` | `account:logo:change`, `OWNER` |
| [Remove the logo](use-cases/remove-logo.md) | Command | `DELETE /accounts/{accountId}/logo` | `account:logo:remove`, `OWNER` |
| [Open the stream](use-cases/open-stream.md) | Query | `GET /accounts/{accountId}/stream` | `account:stream:open`, `OWNER` |
| [Change the languages](use-cases/change-languages.md) | Command | `PUT /accounts/{accountId}/languages` | `account:languages:change`, `OWNER` |
| [Claim the address](use-cases/claim-address.md) | Command | `PUT /accounts/{accountId}/address` | `account:address:claim`, `OWNER` |
| [Sweep unused logos](use-cases/sweep-unused-logos.md) | Command | None: a daily job | `account:logos:sweep`, system |

Every use case can also be refused with the machinery's own codes, listed in `platform`'s errors, which
its file doesn't repeat.

## For agents

It opens one permission to agents, `account:accounts:view`, so an agent reads the account it works in
(its name, languages and products, and what the agent may do there) through one tool,
`account_get_account` (see [Tools](mcp.md)), listed to every agent, since `account` isn't a product.
Everything else stays closed: an agent never changes the account's details, logo, address or
languages, and never opens its stream.

## What it offers other modules

| Through | Function | Called by |
|---|---|---|
| `AccountApi` | `get(accountId)`: name, logo URL, WhatsApp, products, address, languages | `notification`, to name the account in the invite email; `cellar`, for a seller's page and the languages a wine's texts may be in |
| `AccountApi` | `byAddress(address)`: the account with that public address | `cellar`'s public endpoints |
| `AccountApi` | `addressesWith(product, page)`: a page of the accounts with that product on and an address, by address | `cellar`'s List the sellers |
| `ProductGate` | `hasProduct(accountId, product)` | The dispatcher's product check |
| `AccountDirectory` | `openAccounts()`, `openAccountsWith(product)` | Jobs that go account by account; a product's jobs, through the accounts with it on |

## What it needs from `identity`

| Function | For |
|---|---|
| `accountOwnedBy(email)` | Inviting: the account the email owns, if any |
| `inviteOwner(accountId, email, name, language)` | Inviting: the person, their `OWNER` membership and the link, in the invite's transaction |
| `accountsOf(person)` | Listing a person's accounts |
| `ownersOf(accountIds)` | Listing every account: each one's owners' emails, in one query |
| `PermissionGate.granted(actor, accountId)`, through `platform` | Answering an account with what its caller may do in it |

## What it publishes

| Event | When | Heard by |
|---|---|---|
| `LanguagesChanged` | An owner changes the account's languages; it names those removed | `cellar`'s listener `cellar:unpublish-unnamed`; Console, through the account's stream |
