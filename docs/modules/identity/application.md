# identity: application

What the use cases call, and what the module offers other modules. Each use case's own classes are in
its file under `use-cases/`.

## The front door

```mermaid
classDiagram
  class IdentityApi {
    <<interface>>
    +accountOwnedBy(email) AccountId?
    +inviteOwner(account, email, name?, language)
    +accountsOf(person) List~AccountId~
    +ownersOf(accounts) Map~AccountId, List~Email~~
    +person(id) PersonSummary
    +issueLink(link) IssuedLink?
  }
  class PersonSummary {
    +PersonId id
    +PersonName name
    +Email email
    +Language language
  }
  class IssuedLink {
    +MagicLinkId link
    +String token
    +LinkPurpose purpose
    +Instant issuedAt
    +Instant expiresAt
  }
  class PersonName {
    <<value class, front door copy>>
    +String value
    +of(raw)$ PersonName
  }
  class LinkPurpose {
    <<enum, front door copy>>
    SIGN_IN
    INVITE
  }
  class SignInLinkRequested {
    <<Event>>
    +EventHeader header
    +PersonId person
    +MagicLinkId link
    +LinkPurpose purpose
    +AccountId? account
    +UUID? authorization
  }
  IdentityApi ..> PersonSummary
  IdentityApi ..> IssuedLink
```

`PersonName` and `LinkPurpose` are the front door's copies of the domain's, mapped by
`IdentityApiImpl` (see `modules.md`). `SignInLinkRequested` is a plain `Event`: it's raised outside any
account when someone asks for a link, and inside one by an invite, which sets `account`. `authorization` is the pending authorization a
sign-in link was asked from, for the link to return to; an invite never has one. `IssuedLink`
doesn't print its token.

The front door's `PersonName` also carries its codes, `REQUIRED` and `TOO_LONG`, for another module's
`@Refuses`, and its `MAX`, which its spec schema reads (see `web.md`).

## Services, ports, permissions and the Api's implementation

```mermaid
classDiagram
  class IdentityPermissions {
    <<object>>
    SIGN_IN_LINKS_REQUEST
    SESSIONS_OPEN
    SESSIONS_END
    ME_VIEW
    ME_CHANGE_LANGUAGE
    LINKS_DELETE_DEAD
    SESSIONS_DELETE_ENDED
    OAUTH_CLIENTS_REGISTER
    AUTHORIZATIONS_START
    AUTHORIZATIONS_VIEW
    AUTHORIZATIONS_DENY
    AGENTS_CONNECT
    OAUTH_TOKENS_ISSUE
    OAUTH_TOKENS_REVOKE
    AGENTS_LIST
    AGENTS_DISCONNECT
    OAUTH_DATA_DELETE_DEAD
    CONNECTIONS_DELETE_ENDED
  }
  class PersonStore {
    <<Transactional>>
    -Clock clock
    +requestSignInLink(email, authorization?) @OutsideAccount
    +changeLanguage(person, Change~Language~) Person @OutsideAccount
    +inviteOwner(@InAccount account, email, name?, language)
  }
  class PersonReader {
    <<ReadOnly>>
    +get(person) Person @OutsideAccount
    +accountOwnedBy(email) AccountId? @OutsideAccount
    +accountsOf(person) List~AccountId~ @OutsideAccount
    +ownersOf(accounts) Map~AccountId, List~Email~~ @OutsideAccount
    +roleIn(person, account) Role? @OutsideAccount
  }
  class LinkStore {
    <<Transactional>>
    -Clock clock
    +issue(link) Issued? @OutsideAccount
    +deleteDead() Int @OutsideAccount
  }
  class SessionStore {
    <<Transactional>>
    -Clock clock
    +signIn(token, userAgent, replacing?) Opened @OutsideAccount
    +signOut(session) @OutsideAccount
    +touch(session) Boolean @OutsideAccount
    +deleteEnded() Int @OutsideAccount
  }
  class SessionReader {
    <<ReadOnly>>
    +active(tokenHash) Session? @OutsideAccount, deciding with isActive
  }
  class PersonRepository {
    <<interface>>
  }
  class MembershipRepository {
    <<interface>>
  }
  class MagicLinkRepository {
    <<interface>>
  }
  class SessionRepository {
    <<interface>>
  }
  class PermissionCatalogue {
    <<platform>>
  }
  class IdentityApiImpl {
    +accountOwnedBy(email) AccountId?
    +inviteOwner(account, email, name?, language)
    +accountsOf(person) List~AccountId~
    +ownersOf(accounts) Map~AccountId, List~Email~~
    +person(id) PersonSummary
    +issueLink(link) IssuedLink?
    +allows(actor, account, permission) Boolean
    +granted(actor, account) Set~Permission~
  }
  PersonStore --> PersonRepository
  PersonStore --> MembershipRepository
  PersonStore --> MagicLinkRepository
  PersonStore --> EventPublisher
  PersonReader --> PersonRepository
  PersonReader --> MembershipRepository
  LinkStore --> MagicLinkRepository
  SessionStore --> MagicLinkRepository
  SessionStore --> SessionRepository
  SessionReader --> SessionRepository
  IdentityApiImpl --> PersonStore
  IdentityApiImpl --> PersonReader
  IdentityApiImpl --> LinkStore
  IdentityApiImpl --> PermissionCatalogue
  IdentityApiImpl ..|> IdentityApi
  IdentityApiImpl ..|> PermissionGate
```

- `IdentityPermissions` declares `AGENTS_CONNECT`, `AGENTS_LIST` and `AGENTS_DISCONNECT` among its
  `roles`, which `OWNER` grants; `OAUTH_CLIENTS_REGISTER`, `AUTHORIZATIONS_START`,
  `OAUTH_TOKENS_ISSUE` and `OAUTH_TOKENS_REVOKE` among `anonymous`, since the agent calling them holds
  no token yet, or holds one only the endpoint itself checks; `AUTHORIZATIONS_VIEW` and
  `AUTHORIZATIONS_DENY` among `person`; `OAUTH_DATA_DELETE_DEAD` and `CONNECTIONS_DELETE_ENDED` among
  `system`. Its `agents` set is empty: no agent may connect, list or disconnect agents.
- `inviteOwner` and `accountOwnedBy`, when called from `account`'s invite, join its transaction; their
  markers apply only when they open one themselves.
- For an `AgentActor`, `allows` grants a permission only in the agent's own account, never outside
  one, and only when all three hold, read on every check: the permission is open to agents
  (`PermissionCatalogue.openToAgents`); the person's role there, read with `roleIn`, grants it; and
  that role still grants `identity:agents:connect`. So a person who leaves the account, or loses the
  right to connect agents, takes their agents' rights with them on the next call. `granted` answers
  the same: the role's grants among those open to agents, or none when the account isn't the agent's
  or the role no longer grants `identity:agents:connect`.
- `allows` grants a permission the actor's kind holds of its own, as `PermissionCatalogue.own` answers:
  for a person, their own and the anonymous ones, in any account or outside one.
  For a `PersonActor` in an account, it also reads their membership's role there with `roleIn`, on
  every check, and grants a role permission (`PermissionCatalogue.roles`) that the role grants. A
  permission no module declares is never granted.
- `granted` reads the same role and answers the role permissions it grants: every one, for `OWNER`.
  It's empty for an actor that isn't a person or an agent, and for a person with no membership in the
  account.
- `ownersOf(accounts)` answers each account's owners' emails, sorted, in one query; an account with no
  owner is left out. `account` calls it in a transaction outside any account of its own.
- `roleIn` answers the person's role in the account, or none when they have no membership there.
- `IdentityPermissions` is in `application/permission/`; `IdentityApiImpl` in `application/api/`.
- `inviteOwner` takes the person with the email as they are, or creates them with the name and
  language given; adds the `OWNER` membership if they have none in the account; cancels each of
  their open links; and requests an invite link. Its name may be none, as `account`'s invite allows
  for a person who exists: for a new person with none, it refuses with `Invalid`, field
  `person.name`, `identity.person.name.required`, the field named as `account`'s request has it.
- `requestSignInLink` and `inviteOwner` lock an existing person's row, then their links. The person's
  row is what makes two requests for one email, or a request and an invite, wait for each other: the link rows alone don't, since under Postgres's READ COMMITTED a waiting
  `select ... for update` never sees a link the other inserted, and a person may have none. Each reads
  the clock once its locks are held. `requestSignInLink` cancels each open link, and counts only
  sign-in links toward its one a minute.
- `changeLanguage` locks the person's row (`PersonRepository.lock`), resolves the change against
  their language, and updates the row only when it changed. Two changes at once wait for each other,
  and the last one wins, since the command states a fact and carries no version (see Versions in
  `commands.md`).
- `inviteOwner` locks the person's links (`select ... for update`) before cancelling them, and
  `LinkStore.issue` locks its link before issuing it, so an invite and an email being sent wait for
  each other instead of one losing its version check.
- `LinkStore.issue` answers `Issued`, the link and its new `Token`, which `IdentityApiImpl` maps to
  `IssuedLink`; or none when the link is cancelled, used or gone.
- `SessionStore.signIn` finds the link by the token's hash, `use`s it and saves it with the version
  check, without a lock: of two simultaneous sign-ins with one token, the second's update waits for
  the first's row and then matches nothing, and is refused as `identity.link.invalid`, like a used
  link. With `replacing`, the session the browser was signed in with, it ends that session too, as
  `signOut` would. It answers `Opened`, the session's new `Token` and when it expires.
- `signOut` and `touch` lock the session row (`SessionRepository.lock`) and decide again under it, so
  two requests crossing the hour together, or a touch and a sign-out, wait for each other: the second
  touch finds it's no longer due, and a touch never writes back a session that was ended meanwhile.
  `signOut` ends a session that hasn't ended, and does nothing to one that has. `touch` answers
  whether it recorded the use.
- An update that loses its version check is a bug, not a refusal: the store fails loudly. The locks
  above keep it from happening.

## OAuth's services and ports

```mermaid
classDiagram
  class OAuthClientStore {
    <<Transactional>>
    -Clock clock
    +register(name, redirectUris) OAuthClient @OutsideAccount
  }
  class ClientResolver {
    <<service>>
    +resolve(clientId) ResolvedClient
  }
  class ResolvedClient {
    +OAuthClient client
    +Boolean fetched
  }
  class ClientMetadataFetcher {
    <<interface>>
    +fetch(url) ClientMetadata
  }
  class ClientMetadata {
    +String clientId
    +String? clientName
    +List~String~ redirectUris
    +String? tokenEndpointAuthMethod
  }
  class AuthorizationStore {
    <<Transactional>>
    -Clock clock
    +start(resolved, redirectUri, challenge, state) Authorization @OutsideAccount
    +approve(@InAccount account, authorization, person) Approved
    +deny(authorization) Authorization @OutsideAccount
    +redeem(code, clientId, redirectUri, verifier) IssuedTokens @OutsideAccount
    +deleteDead() Int @OutsideAccount
  }
  class AuthorizationReader {
    <<ReadOnly>>
    -Clock clock
    +get(id) AuthorizationView @OutsideAccount
  }
  class ConnectionStore {
    <<Transactional>>
    -Clock clock
    +end(@InAccount account, connection, reason) Boolean
    +deleteInactive(@InAccount account) Int
  }
  class ConnectionReader {
    <<ReadOnly>>
    -Clock clock
    +list(@InAccount account) List~ConnectionView~
  }
  class OAuthTokenStore {
    <<Transactional>>
    -Clock clock
    +refresh(token, clientId) IssuedTokens @OutsideAccount
    +touch(token) Boolean @OutsideAccount
  }
  class OAuthTokenReader {
    <<ReadOnly>>
    +active(value) ActiveOAuthToken? @OutsideAccount
    +connectionOf(value, clientId) Connection? @OutsideAccount
    +liveConnectionOf(value, clientId) Connection? @OutsideAccount
  }
  class ActiveOAuthToken {
    +OAuthToken token
    +Connection connection
  }
  class IssuedTokens {
    +OAuthTokenValue access
    +OAuthTokenValue refresh
    +Duration expiresIn
  }
  class Approved {
    +Connection connection
    +Token code
    +Authorization authorization
  }
  class OAuthIssuer {
    <<configuration>>
    +issuer String
    +resource String
    +resourceMetadata String
    +connectUrl String
  }
  ClientResolver --> OAuthClientReader : a registered client, or a document fetched within a day
  ClientResolver --> ClientMetadataFetcher : a document missing or stale
  ClientResolver ..> ResolvedClient
  class OAuthClientReader {
    <<ReadOnly>>
    +byClientId(clientId) OAuthClient? @OutsideAccount
    +byClientId(raw) OAuthClient? @OutsideAccount
  }
  OAuthClientReader --> OAuthClientRepository
  ClientMetadataFetcher ..> ClientMetadata
  OAuthClientStore --> OAuthClientRepository
  AuthorizationStore --> AuthorizationRepository
  AuthorizationStore --> OAuthClientRepository
  AuthorizationStore --> ConnectionRepository
  AuthorizationStore --> OAuthTokenRepository
  AuthorizationReader --> AuthorizationRepository
  ConnectionStore --> ConnectionRepository
  ConnectionStore --> OAuthTokenRepository
  ConnectionStore --> ChangeHistory : erase, after deleteInactive
  ConnectionReader --> ConnectionRepository
  OAuthTokenStore --> OAuthTokenRepository
  OAuthTokenStore --> ConnectionRepository
  OAuthTokenReader --> OAuthTokenRepository
  OAuthTokenReader --> ConnectionRepository
  OAuthTokenReader ..> ActiveOAuthToken
  AuthorizationStore ..> IssuedTokens
  AuthorizationStore ..> Approved
  OAuthTokenStore ..> IssuedTokens
```

- `ClientResolver` turns a `client_id` into its client, writing nothing. A registered id is read as
  it is, and an unknown one is refused with `identity.oauth_client.unknown`. A metadata document's URL
  is read from `oauth_client` while it was fetched under a day ago; otherwise `ClientMetadataFetcher`
  fetches it, outside any transaction, and the resolver answers the client built from it, new or
  refreshed, `fetched`.
- `AuthorizationStore.start` inserts the authorization and nothing else: it saves no client, since
  anyone may call `/oauth/authorize`. When the resolver fetched the document, the authorization keeps
  it (`ClientDocument`, the client's redirect URIs and `fetchedAt`) with the client's identifier and
  name; otherwise it keeps only those two.
- `AuthorizationReader.get` answers a pending authorization only, deciding as `SessionReader.active`
  does with its clock: none is `NotFound`, `identity.authorization.not_found`, and one that isn't
  pending is refused by the domain's `checkPending`, `identity.authorization.expired` or `answered`.
  It reads no client: what the view shows is on the authorization, and a client named by its
  document has no `oauth_client` row until a person connects it.
- `AuthorizationStore.deny` locks the authorization (`lock`), answering `NotFound` when there's none,
  lets the domain deny it and updates it, outside any account: it writes no account's rows.
- `OAuthIssuer`, the `lume.oauth` settings (see `web.md`), is in `application/service/`, so the use
  cases that answer the agent read the issuer, the resource and the connect page, as the controllers
  do.
- A document is refused with `identity.oauth_client.unreadable` when it can't be fetched or read, when
  its `client_id` isn't exactly its own URL, when it has no `redirect_uris`, or when its
  `token_endpoint_auth_method` is anything but `none` or missing. A name or redirect URIs the
  domain refuses (`ClientName`, `RedirectUri`, over 10) make it unreadable too, never their own
  codes. A document that fails, for any of these, while a copy under 30 days old is kept uses the
  copy (`fetched` false), so a client's site being down doesn't stop its users.
- `AuthorizationStore.approve` runs in the account, as the command's writing transaction. It locks
  the authorization (`lock`), then saves its client: with `upsertDocument` when the authorization
  carries a document, the client built from it as it was fetched (its `fetchedAt`), or by locking
  the registered one by its identifier (`lockByClientId`), so two approvals of one client wait for
  each other. With both locks held, it reads the clock, marks the client used, opens the new
  connection with the authorization's redirect URI, and lets the domain approve the authorization
  into it, refusing one that isn't pending; a refusal rolls back the client it saved. The connection
  is inserted in the account, so it's logged under it. The code's plain value is answered, and on
  the authorization only its hash is stored.
- `AuthorizationStore.redeem` locks the authorization by the code's hash (`lockByCodeHash`), then,
  after that lock, reads its connection with `findAcrossAccounts`, and lets the domain redeem it with
  the connection, which refuses as `identity.oauth_code.invalid` a connection that ended meanwhile;
  a connection that's gone, with its account, is refused the same way. It inserts the first pair of
  tokens and answers `IssuedTokens`, the two values and the access token's lifetime. It writes only
  tables that belong to no account, so it's outside any.
- Both `redeem` and `refresh` check the connection hasn't ended after taking their lock, on the
  authorization or the token, never before. A disconnect racing them ends the connection first, and
  they refuse; or it ends it while they commit, and the pair they made belongs to an ended
  connection, which neither the filter nor a refresh accepts, and which goes with the connection. A
  usable pair never outlives its connection. (The connection itself can't be locked outside its
  account: its `across_accounts` policy is for reading only.)
- `OAuthTokenStore.refresh` locks the refresh token (`lock`, after `findByHash` with the refresh kind)
  and rotates it, then
  inserts the next pair; the old pair's access token is left to expire. It refuses with
  `identity.oauth_token.invalid` a token that isn't a refresh token, has expired, belongs to another
  client, or whose connection has ended. A token already rotated within the last 10 seconds
  (`isInReuseGrace`) is refused the same way, and its connection stays. One rotated earlier throws
  `OAuthTokenReused`, carrying its connection and account, and the transaction rolls back.
- `OAuthCodeReused` and `OAuthTokenReused` are the domain's exceptions, not refusals: the use case
  catches one and calls `ConnectionStore.end` with `REFRESH_REUSED` in the connection's account, then
  refuses. The rolled-back transaction marked nothing written, so `end` is still the command's one
  writing transaction, as `RunImport`'s `fail` after a rolled-back `finish` is.
- `AuthorizationStore.deleteDead` is the sweep's one transaction outside any account: dead
  authorizations, expired access tokens and rotated refresh tokens, tokens whose connection is gone,
  and unused clients, answering the rows deleted in all.
- `ConnectionStore.end` locks the connection, ends it unless it has ended, and deletes its tokens, in
  the account. It answers false only when there's no such connection there, so `DisconnectAgent`
  refuses one that's gone and accepts one that has ended. `deleteInactive` deletes the account's inactive connections
  and their tokens, and erases the deleted connections' change rows right after, with `platform`'s
  `ChangeHistory.erase(account, ConnectionRepository.TABLE, ids)`, which joins the same transaction
  in the same account, as `patterns/retention.md` has every retention delete do.
- `OAuthTokenStore.touch` locks the access token and decides again under it, as `SessionStore.touch`
  does, recording the use at most once an hour.
- `OAuthClientReader.byClientId` takes a `ClientIdentifier`, for `ClientResolver`, or the raw
  `client_id` a request sent, for exchanging, refreshing and revoking, answering none for one not of a
  client id's form as for one no client has.
- `OAuthTokenReader.active` answers a live access token with its connection, read across accounts,
  or none when the token or its connection is gone, expired or ended; it reads no client, since the
  connection names it and the agent's actor needs only its id, and the foreign key keeps it while the
  connection is; it reads only access tokens (`findByHash` with the access kind). `connectionOf` answers the
  connection of one of the client's refresh tokens, live or not, for refreshing, which tells reuse
  from a bad token; `liveConnectionOf` answers it only for a live token of either kind, for revoking.

## Fetching a client's metadata document

`HttpClientMetadataFetcher`, in `adapter/agent/`, implements `ClientMetadataFetcher`. The URL comes
from whoever calls `/oauth/authorize`, so it's fetched as if hostile:

- `https` only, on port 443, with no user or password in it; no redirect is followed. A registered
  client's id isn't a URL, and is refused the same way, without a call.
- It resolves the host itself and checks every address it answers, after turning an IPv4-mapped
  or -compatible IPv6 address into its IPv4 form. It refuses the fetch when any address is
  unspecified, loopback, private (RFC 1918), link-local, unique-local, carrier-grade NAT, multicast or
  broadcast, or in `0.0.0.0/8`, `192.0.0.0/24`, `198.18.0.0/15`, `240.0.0.0/4`,
  `64:ff9b::/96`, `2002::/16` or `2001::/32`; then it connects to an address it checked, so a DNS
  answer can't change between the check and the connection. The TLS check still uses the host's
  name. An address written in the URL is checked the same way.
- 5 seconds in all, from resolving the host to the body's last byte, and at most 5 KB (5,120 bytes)
  of `application/json` in a 2xx answer; a larger or other body, or another status, is refused.
- It reads `client_id`, `client_name`, `redirect_uris` and `token_endpoint_auth_method`, and ignores
  the rest. A `client_id` that's missing, or a field of the wrong type, makes the document
  unreadable; a missing or `null` `redirect_uris` reads as none, which `ClientResolver` refuses.
- Each fetch is one outside call, logged and timed by `OutsideCalls` as service `client-metadata`,
  operation `fetch`, except a fetch refused for its address, which made no call; a failure is
  answered as `identity.oauth_client.unreadable`, never `Unavailable`,
  since it's the client's site, not a service lume needs.

How it's built:

- Spring's `RestClient`, for the outgoing call's span (see `patterns/tracing.md`), on Apache
  HttpClient 5. Java's own `HttpClient` can't be given the addresses to dial; Apache's can, through
  its `DnsResolver`.
- `CheckedDns` is that `DnsResolver`: it resolves the host once and answers its addresses only when
  `RefusedAddresses` refuses none of them, so the connection dials only addresses it checked. The
  lookup gives up at 5 seconds; it runs on a thread of its own, since a blocking lookup can't be
  interrupted.
- `ClientMetadataConfig.client` builds the client: no redirects, retries, cookies, compression or
  kept connections, and no system proxy. Its pool allows 1,000 fetches at once, so fetches stalled
  on slow sites don't make others wait for a connection. Connecting and each read time out at 5
  seconds, and each request is cancelled at 5 seconds from when it's made, which closes its
  connection wherever it is, so an answer trickling in can't outlast the limit.
- The resolver, the address check, the trusted certificates and the https port are the adapter's
  constructor's, so its own test can reach WireMock on loopback and on its own port (see
  `testing.md`); the application gives the system's resolver, `RefusedAddresses`, the JDK's trusted
  certificates and 443.

## Views

```mermaid
classDiagram
  class MeView {
    +PersonId id
    +String name
    +Email email
    +Language language
  }
```

```mermaid
classDiagram
  class AuthorizationView {
    +AuthorizationId id
    +ClientName clientName
    +String clientId
    +OAuthClientKind clientKind
    +String redirectHost
    +Instant expiresAt
  }
  class ConnectionView {
    +ConnectionId id
    +ClientName clientName
    +String redirectHost
    +PersonId person
    +String personName
    +Instant connectedAt
    +Instant lastUsedAt
  }
```

- `AuthorizationView` answers a pending authorization only: what Console shows before the person
  allows it. `redirectHost` is the host of the authorization's own redirect URI, the one the agent
  asked with and the code would go to, never another of its client's. `clientKind`, read from the
  authorization's `clientId` (`ClientIdentifier.isDocument`), tells Console how to name the client: a
  `METADATA_DOCUMENT` one by its document's host, from `clientId`, since the URL names who publishes
  it; a `REGISTERED` one as unverified, since anyone can register any name. Either way the page shows
  `redirectHost`, where the code would go.
- `ConnectionView` is one connected agent, as Settings lists it. `redirectHost` is the host of the
  redirect URI its connection was made with (`connection.redirect_uri`).

## Error codes

| Constant | Code | Params |
|---|---|---|
| `EMAIL_UNKNOWN` | `identity.email.unknown` | None |
| `LINK_TOO_SOON` | `identity.link.too_soon` | `retryAfter`: seconds |
| `LINK_INVALID` | `identity.link.invalid` | None |
| `NAME_TOO_LONG` | `identity.person.name.too_long` | `max`: 80 |
| `NAME_REQUIRED` | `identity.person.name.required` | None |
| `OAUTH_CLIENT_UNKNOWN` | `identity.oauth_client.unknown` | None |
| `OAUTH_CLIENT_UNREADABLE` | `identity.oauth_client.unreadable` | None |
| `OAUTH_REDIRECT_INVALID` | `identity.oauth_client.redirect_invalid` | None |
| `OAUTH_CLIENT_NAME_INVALID` | `identity.oauth_client.name_invalid` | `max`: 100 |
| `OAUTH_REDIRECTS_TOO_MANY` | `identity.oauth_client.redirects_too_many` | `max`: 10 |
| `OAUTH_AUTH_METHOD_UNSUPPORTED` | `identity.oauth_client.auth_method_unsupported` | None |
| `AUTHORIZATION_NOT_FOUND` | `identity.authorization.not_found` | None |
| `AUTHORIZATION_EXPIRED` | `identity.authorization.expired` | None |
| `AUTHORIZATION_ANSWERED` | `identity.authorization.answered` | None |
| `OAUTH_REQUEST_INVALID` | `identity.oauth_request.invalid` | `parameter`: the one at fault |
| `OAUTH_RESOURCE_INVALID` | `identity.oauth_request.resource_invalid` | None |
| `OAUTH_GRANT_TYPE_UNSUPPORTED` | `identity.oauth_request.grant_type_unsupported` | None |
| `OAUTH_CODE_INVALID` | `identity.oauth_code.invalid` | None |
| `OAUTH_TOKEN_INVALID` | `identity.oauth_token.invalid` | None |
| `AGENT_NOT_FOUND` | `identity.agent.not_found` | None |

The codes the OAuth endpoints answer are mapped to OAuth's own errors by `OAuthController` (see
`web.md`); Console reads the others as any of the API's codes.
