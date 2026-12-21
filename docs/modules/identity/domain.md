# identity: domain

The rules: people, memberships, links, sessions, roles, and the agents people connect. Pure Kotlin.

```mermaid
classDiagram
  class Person {
    +PersonId id
    +PersonName name
    +Email email
    +Language language
    +Instant createdAt
    +Long version
    +create(name, email, language, now)$ Person
    +changeLanguage(language) Boolean
  }
  class Membership {
    +MembershipId id
    +AccountId account
    +PersonId person
    +Role role
    +Instant createdAt
    +Long version
    +owner(account, person, now)$ Membership
  }
  class MagicLink {
    +MagicLinkId id
    +PersonId person
    +LinkPurpose purpose
    +Instant createdAt
    +TokenHash? tokenHash
    +Instant? issuedAt
    +Instant? expiresAt
    +Instant? usedAt
    +Instant? cancelledAt
    +Long version
    +request(person, purpose, now)$ MagicLink
    +issue(tokenHash, now)
    +use(now)
    +cancel(now)
    +isOpen Boolean
    +Instant deadSince
    +isLive(now) Boolean
    +isDead(now) Boolean
  }
  class Session {
    +SessionId id
    +PersonId person
    +TokenHash tokenHash
    +String userAgent
    +Instant createdAt
    +Instant lastUsedAt
    +Instant? endedAt
    +Long version
    +Instant expiresAt
    +Instant endedSince
    +open(person, tokenHash, userAgent, now)$ Session
    +isTouchDue(now) Boolean
    +touch(now) Boolean
    +end(now)
    +isActive(now) Boolean
  }
  class Token {
    <<value class>>
    +String value
    +generate()$ Token
    +parse(raw)$ Token?
    +hash() TokenHash
  }
  class TokenHash {
    <<value class>>
    +ByteArray value
  }
  class PersonName {
    <<value class>>
    +String value
    +of(raw)$ PersonName
  }
  class LinkPurpose {
    <<enum>>
    SIGN_IN
    INVITE
    +Duration lifetime
  }
  class Role {
    <<enum>>
    OWNER
    +grants(permission) Boolean
  }
  Person "1" --> "*" Membership
  Person "1" --> "*" MagicLink
  Person "1" --> "*" Session
  Membership --> Role
  MagicLink --> LinkPurpose
  MagicLink ..> TokenHash
  Session ..> TokenHash
  Token ..> TokenHash
```

- `PersonName` is 1 to 80 characters, trimmed. Its `toString()` prints `PersonName(***)`.
- A link is requested with no token. `issue` stores its token's hash and sets `expiresAt` from its
  purpose's lifetime. It can issue a link again while it's unused and uncancelled, replacing the token
  and restarting its lifetime, so an email that failed to send can be retried with a working link. Its
  lifetimes: 15 minutes to sign in, 7 days for an invite. It's live while issued, unused,
  uncancelled and unexpired; dead once used, cancelled or expired, or requested and never issued for
  over a day. `deadSince` is when it died, the earliest of those, and `isDead(now)` is whether that
  is past; a link issued again dies from its new expiry.
- `use` refuses a link that isn't live with `Unauthenticated`, `identity.link.invalid`, then marks it used. Saved with the
  version check, so of two simultaneous sign-ins with one token only one succeeds; the other's stale
  update is refused the same way.
- `touch` records a session as used, and answers true at most once an hour, so it's saved that rarely;
  `isTouchDue` says whether it would, without changing it. A session is active until it ends, or until
  30 days pass without use: `expiresAt` is 30 days after its last recorded use. `end` takes only a
  session that hasn't ended, and fails loudly otherwise. `endedSince` is when it stopped being active,
  the earlier of `endedAt` and `expiresAt`, so a session signed out after it expired ended when it
  expired.
- A dead link is kept a day after `deadSince`, and a session 30 days after `endedSince`, then the
  daily jobs delete them (`KEPT_DEAD`, `KEPT_ENDED`).
- A session keeps the user agent it was opened with, cut to 512 characters; a request with none
  keeps an empty one.
- A token is 32 random bytes, written as base64url without padding (43 characters), for the link's
  fragment and the request that signs in. Its hash is the SHA-256 of the bytes, not of the text, and
  only the hash is ever stored. Neither prints itself: `Token(***)`, `TokenHash(***)`. `parse` answers
  a token only for text of that form, 43 base64url characters, and none otherwise.
- A link is open while it's unused and uncancelled. `issue` and `cancel` take only an open link, and
  fail loudly otherwise: a caller decides with `isOpen` first.
- `ConnectionId` and `OAuthClientId` are `platform.security`'s, beside `SessionId`, since `AgentActor` carries
  them. `MagicLinkId` is in `shared`, since other modules pass it back (`issueLink`); `MembershipId` is the
  domain's own. Each entity's id is a UUIDv7 made at its creation moment.
- A person owns at most one account. Nothing in `identity` holds that rule: `account`'s invite
  upholds it, checking `accountOwnedBy` again under its lock on the email.
- `OWNER` grants every permission, including those added later. Which permissions a role may hold at
  all is `PermissionCatalogue.roles`, which the gate checks first (see `application.md`).
- `IdentityErrors`, in `domain/error/`, holds the module's codes, with `application.md`'s table.

## OAuth

The OAuth side of Agents: the clients an agent connects through, the authorization a person answers in
Console, the connection it opens in one account, and the connection's tokens.

```mermaid
classDiagram
  class OAuthClient {
    +OAuthClientId id
    +ClientIdentifier clientId
    +OAuthClientKind kind
    +ClientName name
    +List~RedirectUri~ redirectUris
    +Instant? fetchedAt
    +Instant createdAt
    +Instant lastUsedAt
    +Long version
    +checkRedirectCount(count)$
    +register(name, redirectUris, now)$ OAuthClient
    +fromDocument(clientId, name, redirectUris, now)$ OAuthClient
    +refresh(name, redirectUris, now)
    +isStale(now) Boolean
    +isServable(now) Boolean
    +use(now)
    +accepts(redirectUri) Boolean
  }
  class ClientIdentifier {
    <<value class>>
    +String value
    +parse(raw)$ ClientIdentifier
    +isDocument Boolean
    +registered(now)$ ClientIdentifier
  }
  class OAuthClientKind {
    <<enum>>
    METADATA_DOCUMENT
    REGISTERED
  }
  class ClientName {
    <<value class>>
    +String value
    +of(raw)$ ClientName
    +orHostOf(raw, uri)$ ClientName
  }
  class RedirectUri {
    <<value class>>
    +String value
    +of(raw)$ RedirectUri
    +isLoopback Boolean
    +host String
    +matches(sent) Boolean
    +withQuery(params) String
    +withError(error, state, issuer) String
  }
  class Authorization {
    +AuthorizationId id
    +AuthorizationRequest request
    +Instant createdAt
    +Instant expiresAt
    +Approval? approval
    +Instant? usedAt
    +Instant? deniedAt
    +Long version
    +start(request, now)$ Authorization
    +approve(connection, codeHash, now)
    +deny(now)
    +redeem(connection, clientId, redirectUri, verifier, now)
    +isPending(now) Boolean
    +checkPending(now)
    +Instant deadSince
  }
  class AuthorizationRequest {
    +ClientIdentifier clientId
    +ClientName clientName
    +ClientDocument? document
    +RedirectUri redirectUri
    +CodeChallenge codeChallenge
    +String? state
    +STATE_MAX$
    +isState(value)$ Boolean
  }
  class Approval {
    +ConnectionId connection
    +TokenHash codeHash
    +Instant codeExpiresAt
  }
  class ClientDocument {
    +List~RedirectUri~ redirectUris
    +Instant fetchedAt
  }
  class CodeChallenge {
    <<value class>>
    +String value
    +of(raw)$ CodeChallenge
    +verifies(verifier) Boolean
  }
  class CodeVerifier {
    <<value class>>
    +String value
    +of(raw)$ CodeVerifier
  }
  class Connection {
    +ConnectionId id
    +AccountId account
    +PersonId person
    +OAuthClientId client
    +RedirectUri redirectUri
    +Instant createdAt
    +Instant? endedAt
    +ConnectionEndReason? endReason
    +Long version
    +open(account, person, client, redirectUri, now)$ Connection
    +end(reason, now)
    +isEnded Boolean
  }
  class ConnectionEndReason {
    <<enum>>
    DISCONNECTED
    REVOKED
    REFRESH_REUSED
    MEMBERSHIP_GONE
  }
  class OAuthToken {
    +OAuthTokenId id
    +ConnectionId connection
    +OAuthTokenKind kind
    +TokenHash tokenHash
    +Instant createdAt
    +Instant expiresAt
    +Instant? lastUsedAt
    +Instant? rotatedAt
    +Long version
    +pair(connection, now)$ IssuedPair
    +isLive(now) Boolean
    +isTouchDue(now) Boolean
    +touch(now) Boolean
    +rotate(now)
    +isInReuseGrace(now) Boolean
    +Instant lastUse
  }
  class OAuthTokenKind {
    <<enum>>
    ACCESS
    REFRESH
    +Duration lifetime
    +String prefix
  }
  class OAuthTokenValue {
    <<value class>>
    +OAuthTokenKind kind
    +Token token
    +generate(kind)$ OAuthTokenValue
    +parse(raw)$ OAuthTokenValue?
    +hash() TokenHash
  }
  class IssuedPair {
    +OAuthToken access
    +OAuthTokenValue accessValue
    +OAuthToken refresh
    +OAuthTokenValue refreshValue
  }
  OAuthClient --> OAuthClientKind
  OAuthClient --> ClientIdentifier
  OAuthClient --> "1..10" RedirectUri
  Authorization --> AuthorizationRequest
  Authorization --> Approval : once approved
  AuthorizationRequest ..> OAuthClient : names, by clientId
  AuthorizationRequest --> ClientDocument : a document fetched at the start
  AuthorizationRequest --> CodeChallenge
  Authorization ..> CodeVerifier : redeem
  Approval --> Connection : approved into
  Connection --> ConnectionEndReason
  Connection "1" --> "*" OAuthToken
  OAuthToken --> OAuthTokenKind
  OAuthToken ..> IssuedPair
  OAuthTokenValue ..> TokenHash
  OAuthTokenValue --> Token
```

- **A client** is what an agent connects through: Claude, ChatGPT, Claude Code, or an agent of the
  customer's own. It's one of two kinds:
  - `METADATA_DOCUMENT`: its `clientId` is the https URL of its client ID metadata document, which
    `identity` fetches and keeps, refreshing it once it's a day old (`isStale`, `fetchedAt`,
    `STALE_AFTER`). A copy under 30 days old still serves when a new document fails, unfetched or
    refused (`isServable`, `SERVES_STALE`). The document's `client_name` and `redirect_uris` are
    copied onto the client by `fromDocument` and `refresh`, which checks their count as
    `fromDocument` does; `refresh` takes a `METADATA_DOCUMENT` client only, and fails loudly
    otherwise.
  - `REGISTERED`: registered through dynamic client registration; its `clientId` is
    `lume-client-` and a UUIDv7, made by `ClientIdentifier.registered(now)`.

  `ClientIdentifier.parse` takes an https URL with a path and no fragment, at most 2,000 characters
  (`isDocument`), or a registered id's form; anything else is refused with
  `identity.oauth_client.unknown`. Clients are public: none holds a secret.
- `ClientName` is 1 to 100 characters, trimmed, with control characters refused. A client that sends
  no name, or only spaces, takes the host of its first redirect URI, or of its metadata document's URL
  (`orHostOf`), cut to 100 characters. The name proves nothing, since anyone can register any name; Console shows the
  redirect host beside it.
- `RedirectUri` is an `https` URI, or an `http` one on a loopback host (`127.0.0.1`, `[::1]` or
  `localhost`; `localhost` is taken, as decided, since some clients use it), with no fragment and at most 2,000 characters; anything else is refused with
  `identity.oauth_client.redirect_invalid`. A client has 1 to 10; `register` and `fromDocument`
  refuse none, or more than 10, with `identity.oauth_client.redirects_too_many`, through
  `checkRedirectCount`, which registration's controller also calls before anything is counted. Private-use schemes, such as
  `vscode://` (RFC 8252, 7.1), aren't taken, as decided for now: a desktop agent connects through a
  loopback redirect. `matches` compares exactly, character
  for character, except that a loopback URI matches whatever port is sent (RFC 8252, 7.3), for an
  agent on the person's own machine such as Claude Code. `accepts` asks whether any of the client's
  URIs matches. `withQuery(params)` adds parameters to the URI, keeping a query it already has and
  joining with `&`, for the answers sent back to it. `withError` is OAuth's error answer through it:
  `error`, `state` when there is one, and `iss`, the issuer, as both `/oauth/authorize`'s errors and
  a denial send it.
- `use` records when the client was last connected, which the sweep reads.
- A client is saved only when a person connects it. Starting an authorization is anonymous, so it
  writes no client: a metadata document fetched at the start travels on the authorization's request as its
  `document`, a `ClientDocument` with its redirect URIs and when it was fetched, and Allow an authorization
  saves it, inserting the client or refreshing it. A document client is saved by its `clientId`,
  one row per URL, however many connect it at once (see `persistence.md`).
- **An authorization** is one agent's request to connect, from the moment the agent sends the person
  to `/oauth/authorize` until the person answers it and the agent redeems its code. `start` makes it
  pending for 10 minutes, keeping its `AuthorizationRequest`, what the agent asked with: the client's
  `clientId` and name as they were then, its `document` when one was fetched, the redirect URI, the
  challenge and `state`. `state` is the agent's own value, sent back with the answer untouched: at
  most 1,000 characters (`STATE_MAX`), each printable ASCII, `%x20-7E` (RFC 6749, Appendix A.5, as
  decided), which `AuthorizationRequest.isState` checks.
- `approve` takes a pending authorization only, and refuses otherwise: `Refused`,
  `identity.authorization.expired` after its 10 minutes, `identity.authorization.answered`
  once approved or denied. It records its `Approval`: the connection it opened and the hash of a
  new one-use code, valid 1 minute (`codeExpiresAt`), all three set together. `deny` takes a pending one the same way, and records `deniedAt`. `checkPending` is the refusal both make, for a caller that only reads one, answered before expired: an approved or denied one is `answered` even after its 10 minutes.
- `redeem` takes an approved authorization, with the connection it opened, whose code is unused and
  inside its minute, whose client is the one sending it, whose redirect URI is the one it was started
  with, character for character (RFC 6749, 4.1.3: not `matches`, so a loopback one on another port
  is refused), whose challenge the verifier meets, and whose connection hasn't ended; it marks the
  code used (`usedAt`). Every other case is refused alike, `Refused`, `identity.oauth_code.invalid`,
  so an agent can't tell them apart. A code already used is checked first, and is
  `OAuthCodeReused`, an exception of the domain carrying the connection's account and id, which the
  use case turns into ending that connection and the same refusal (RFC 6749, 4.1.2: a code used
  twice revokes what it issued). The authorization knows its connection only by id, so the caller
  reads the connection and passes it in.
- `CodeChallenge` is S256 only: 43 base64url characters, the SHA-256 of the verifier's ASCII.
  `CodeVerifier` is 43 to 128 characters of `[A-Za-z0-9-._~]` (RFC 7636). Anything else is refused
  with `identity.oauth_request.invalid`, its `parameter` `code_challenge` or `code_verifier`. Neither
  prints itself.
- An authorization is pending while unanswered and inside its 10 minutes. It's dead once denied,
  used, or expired: `deadSince` is the earliest of `deniedAt`, `usedAt`, the approval's `codeExpiresAt` and, when it
  was never answered, `expiresAt`. Dead authorizations are kept a day, then the sweep deletes them
  (`Authorization.KEPT_DEAD`).
- **A connection** is one person's agent, through one client, in one account: what Console lists as a
  connected agent. `open` starts it when the person allows it, keeping the redirect URI the
  authorization used, whose host Console shows; `end` takes one that hasn't ended, with
  its reason, and fails loudly otherwise: a caller decides with `isEnded` first. Its reasons:

  | Reason | When |
  |---|---|
  | `DISCONNECTED` | Someone disconnected it in Console |
  | `REVOKED` | The agent revoked one of its tokens (RFC 7009) |
  | `REFRESH_REUSED` | A refresh token, or a code, was used a second time: someone else holds it |
  | `MEMBERSHIP_GONE` | Its person no longer holds `identity:agents:connect` in its account, by leaving it or by a change of role, found at the agent's next refresh |

- A connection keeps its latest refresh token, the one not yet rotated, until it ends or is deleted,
  even past its expiry; ending a connection deletes its tokens. So a connection that hasn't ended
  holds a refresh token from the moment its code is exchanged, and one that holds none never had its
  code exchanged.
- A connection is active while it hasn't ended and its latest refresh token hasn't expired. One whose
  agent never exchanged its code, or went 30 days without refreshing, isn't active, and isn't listed.
  It stops being active when it ends (`endedAt`), when its latest refresh token expires, or, when its
  code was never exchanged, at its creation. When it was last used is the latest of its tokens'
  `lastUse`.
- **A token** is an access token, for 1 hour, or a refresh token, for 30 days. `pair` makes both at
  once, with their values. An access token is live until it expires; a refresh token until it
  expires or is rotated. `rotate` takes a live refresh token only, and fails loudly otherwise: the
  caller decides with `isLive` first. A rotated one presented again within 10 seconds of its rotation
  (`OAuthToken.REUSE_GRACE`, `isInReuseGrace(now)`) is refused without consequence, since an agent
  that sent two refreshes at once, or lost the first answer, does that; presented later, it's reuse,
  and its connection ends.
  `touch` records an access token's use, and answers true on its first use, then at most once an hour
  from `lastUsedAt`, as a session's does; `isTouchDue` says whether it would. Counted from
  `createdAt`, an access token, which lives an hour, would never be recorded, and from its first use
  it expires before a second is due, so each is recorded once;
  `lastUse` is `lastUsedAt`, or `rotatedAt` for a refresh token, or else `createdAt`.
- `OAuthTokenValue` is the token the agent holds: its kind's prefix, `lume_at_` or `lume_rt_`, then a
  `Token`, 43 base64url characters. The prefix tells an agent's token from a session's at a glance,
  for the filters and for secret scanners. Its hash is the `Token`'s, the SHA-256 of its 32 bytes, and
  only the hash is stored. It prints `OAuthTokenValue(***)`. `parse` answers one only for text of that
  form, and none otherwise.
- The authorization code is a plain `Token`, kept only as its hash on the authorization. The one
  other place it's kept is Allow an authorization's stored result (see that use case).
- `OAuthClientId`, `ConnectionId` are in `platform.security`, beside `SessionId`, since `AgentActor`
  carries them; `AuthorizationId` and `OAuthTokenId` are the domain's own. Each is a UUIDv7 made
  at its creation moment.
- Access tokens and rotated refresh tokens are kept a day after they expire
  (`OAuthToken.KEPT_EXPIRED`); a connection's latest refresh token stays with it. A connection is
  kept 30 days after it stopped being active, as above, then deleted with its tokens
  (`Connection.KEPT_INACTIVE`): an ended one 30 days from `endedAt`. Clients no connection nor
  kept authorization names, last used 90 days ago, go too (`OAuthClient.KEPT_UNUSED`). The daily
  sweeps do it.
