# identity

Who people are, which accounts they belong to and in what role, how they sign in, the agents they
connect, and what each actor may do. A person spans accounts: one sign-in reaches every account they belong to. In Foundation every
membership is an owner's; other roles, and roles per venue, come with the releases that add them.

| Part | Holds |
|---|---|
| [Domain](domain.md) | Person, membership, links, sessions, roles; agents' clients, authorizations, connections and tokens |
| [Application](application.md) | The front door, the services, the ports, views, permissions, errors and the `Api`'s implementation |
| [Web](web.md) | The controllers, their requests and responses, and the OAuth endpoints |
| [Security](security.md) | The filters that turn credentials into the actor |
| [Persistence](persistence.md) | The tables and the repositories |
| [Jobs](jobs.md) | The daily link, session and agent sweeps |
| [Test fixtures](testing.md) | `aPerson()`, `anOwner(account)`, `makeOwner(account, person)`, `removeMembership(account, person)`, `signedIn(person)`, `signIn(person)`, `aLiveLink(person)`, `aClient()`, `aPendingAuthorization(client)`, `aConnection(account, person, client)`, `connected(agent)`, `endConnection(agent, reason)` |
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
| [Register an agent client](use-cases/register-agent-client.md) | Command | `POST /oauth/register` | `identity:agent-clients:register`, anonymous |
| [Start an agent authorization](use-cases/start-agent-authorization.md) | Command | `GET /oauth/authorize`, answering a redirect | `identity:agent-authorizations:start`, anonymous |
| [Get an agent authorization](use-cases/get-agent-authorization.md) | Query | `GET /identity/agent-authorizations/{id}` | `identity:agent-authorizations:view`, every person |
| [Connect an agent](use-cases/connect-agent.md) | Command | `POST /accounts/{accountId}/identity/agents` | `identity:agents:connect`, `OWNER` |
| [Deny an agent authorization](use-cases/deny-agent-authorization.md) | Command | `POST /identity/agent-authorizations/{id}/denial` | `identity:agent-authorizations:deny`, every person |
| [Exchange an authorization code](use-cases/exchange-agent-code.md) | Command | `POST /oauth/token`, `grant_type=authorization_code` | `identity:agent-tokens:issue`, anonymous |
| [Refresh an agent's tokens](use-cases/refresh-agent-tokens.md) | Command | `POST /oauth/token`, `grant_type=refresh_token` | `identity:agent-tokens:issue`, anonymous |
| [Revoke an agent token](use-cases/revoke-agent-token.md) | Command | `POST /oauth/revoke` | `identity:agent-tokens:revoke`, anonymous |
| [List the connected agents](use-cases/list-agents.md) | Query | `GET /accounts/{accountId}/identity/agents` | `identity:agents:list`, `OWNER` |
| [Disconnect an agent](use-cases/disconnect-agent.md) | Command | `DELETE /accounts/{accountId}/identity/agents/{connectionId}` | `identity:agents:disconnect`, `OWNER` |
| [Delete dead agent data](use-cases/delete-dead-agent-data.md) | Command | None: a daily job | `identity:agents:delete-dead`, system |
| [Delete ended connections](use-cases/delete-ended-connections.md) | Command | None: a daily job, per account | `identity:agents:delete-ended`, system |

Most of them are outside any account, so they're neither claimed nor logged. Connect an agent,
Disconnect an agent and Delete ended connections name their account and are claimed and logged under
it. Exchanging a code, refreshing and revoking don't name one, but when one ends a connection, it's
logged under the connection's account as its writing transaction opens, as `account`'s invite is (see
`patterns/commands.md`). Every use case can also be refused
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
| `PermissionGate` | `allows(actor, account, permission)`, an `AgentActor`'s included (see `application.md`) | The dispatcher |
| `PermissionGate` | `granted(actor, account)`: every permission the actor's role grants there | `account`, answering an account with its caller's permissions |
| `SignInLinkRequested` | An event: a link was asked for, with the person, the link, its purpose and, for an invite, the account | `notification` listens |

It needs nothing from other modules. From `platform` it uses `AccountDirectory`, which `account`
implements, for `AgentSweep`'s accounts.
