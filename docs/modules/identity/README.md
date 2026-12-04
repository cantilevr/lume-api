# identity

Who people are, which accounts they belong to and in what role, how they sign in, and what each actor
may do. A person spans accounts: one sign-in reaches every account they belong to. In Foundation every
membership is an owner's; other roles, and roles per venue, come with the releases that add them.

| Part | Holds |
|---|---|
| [Domain](domain.md) | Person, membership, links, sessions, roles |
| [Application](application.md) | The front door, the services, the ports, views, permissions, errors and the `Api`'s implementation |
| [Web](web.md) | The controller, and its requests and responses |
| [Security](security.md) | The filters that turn credentials into the actor |
| [Persistence](persistence.md) | The tables and the repositories |
| [Jobs](jobs.md) | The daily link and session sweeps |
| [Test fixtures](testing.md) | `aPerson()`, `anOwner(account)`, `makeOwner(account, person)`, `removeMembership(account, person)`, `signedIn(person)`, `signIn(person)`, `aLiveLink(person)` |
| `use-cases/` | One file per use case: its command or query, permission, refusals and flow |

## Use cases

| Use case | Kind | Endpoint | Permission, held by |
|---|---|---|---|
| [Ask for a sign-in link](use-cases/request-sign-in-link.md) | Command | `POST /identity/sign-in-links` | `identity:sign-in-links:request`, anonymous |
| [Sign in](use-cases/sign-in.md) | Command | `POST /identity/sessions` | `identity:sessions:open`, anonymous |
| [Sign out](use-cases/sign-out.md) | Command | `DELETE /identity/sessions/current` | `identity:sessions:end`, every person |
| [Get me](use-cases/get-me.md) | Query | `GET /identity/me` | `identity:me:view`, every person |
| [Change my language](use-cases/change-my-language.md) | Command | `PATCH /identity/me` | `identity:me:change-language`, every person |
| [Delete dead links](use-cases/delete-dead-links.md) | Command | None: a daily job | `identity:links:delete-dead`, system |
| [Delete ended sessions](use-cases/delete-ended-sessions.md) | Command | None: a daily job | `identity:sessions:delete-ended`, system |

All of them are outside any account, so none is claimed or logged. Every use case can also be refused
with the machinery's own codes, listed in `platform`'s errors.

## What it offers other modules

| Through | Function | Called by |
|---|---|---|
| `IdentityApi` | `accountOwnedBy(email)`: the account the email owns, or none | `account`, inviting |
| `IdentityApi` | `inviteOwner(account, email, name, language)`: the person if new, with the name (refused as field `person.name`, `identity.person.name.required`, when there's none), their `OWNER` membership if missing, a requested invite link, and `SignInLinkRequested` | `account`, inviting, in its transaction |
| `IdentityApi` | `accountsOf(person)`: the accounts the person belongs to | `account`, listing my accounts |
| `IdentityApi` | `ownersOf(accounts)`: each account's owners' emails, sorted; an account with none is left out | `account`, listing every account |
| `IdentityApi` | `person(id)`: `PersonSummary`, with name, email and language | `notification`, addressing the email |
| `IdentityApi` | `issueLink(link)`: issues the link, or issues it again with a new token if it's unused and uncancelled, and returns `IssuedLink`, its token and expiry; or none if it was cancelled or used meanwhile, or no longer exists | `notification`, sending the email |
| `PermissionGate` | `allows(actor, account, permission)` | The dispatcher |
| `PermissionGate` | `granted(actor, account)`: every permission the actor's role grants there | `account`, answering an account with its caller's permissions |
| `SignInLinkRequested` | An event: a link was asked for, with the person, the link, its purpose and, for an invite, the account | `notification` listens |

It needs nothing from other modules.
