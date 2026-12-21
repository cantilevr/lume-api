# identity: test fixtures

```mermaid
classDiagram
  class PersonBuilder {
    <<test fixture>>
    +aPerson(email, name, language) TestPerson @OutsideAccount
    +anOwner(@InAccount account) TestPerson
    +makeOwner(@InAccount account, person TestPerson) Membership
    +removeMembership(@InAccount account, person TestPerson)
    +aRequestedLink(person TestPerson, purpose) MagicLinkId @OutsideAccount
    +cancelLink(link MagicLinkId) @OutsideAccount
  }
  class TestPerson {
    +Person person
    +PersonActor actor
  }
  class SessionBuilder {
    <<test fixture>>
    +signedIn(person TestPerson) Consumer~HttpHeaders~
    +signIn(person TestPerson, userAgent) Token
    +aLiveLink(person TestPerson, purpose) LiveLink
    +issueAgain(link MagicLinkId) Token
    +sessionOf(token) Session
    +withCookie(token)$ Consumer~HttpHeaders~
  }
  PersonBuilder ..> Person : create
  PersonBuilder ..> Membership : owner
  PersonBuilder ..> PersonRepository : insert
  PersonBuilder ..> MembershipRepository : insert
  PersonBuilder ..> MagicLinkRepository : insert, cancel
  SessionBuilder ..> PersonBuilder : aRequestedLink
  SessionBuilder ..> IdentityApi : issueLink
  SessionBuilder ..> SessionStore : signIn, for the session's token
  SessionBuilder ..> SessionRepository : sessionOf
```

- `aPerson()` takes every argument with a default: a random email and name, `pt`.
- `makeOwner(account, person)` adds an `OWNER` membership in the account to a person who exists.
  `removeMembership(account, person)` deletes it again, as removing a member will, for the test that
  the gate reads the role on every check.
- `aRequestedLink(person, purpose)` makes a requested link, a sign-in one by default, and publishes
  nothing, so `notification`'s listener never issues it behind the test's back; `cancelLink(link)`
  cancels it, as asking for a newer one would. Tests of issuing a link use these, not an invite.
- `anOwner(account)` makes a person and their `OWNER` membership. It takes an `AccountId`, so
  `identity`'s fixtures don't depend on `account`'s.
- `TestPerson.actor` is a `PersonActor` with a fresh session id and no session row: use case tests
  never read the session. A test that needs a real one, such as signing out, uses `SessionBuilder`.
- `IdentityFixtures` imports them, and `AgentBuilder`, `ClientRows`, `AuthorizationRows`, `ConnectionRows` and `OAuthTokenRows` below, with the fixtures
  `identity`'s own tests use: `platform`'s `InCommand`, to call the front door as `account`'s invite would; `LinkRows` reads a link's stored hash, marks a link used directly, for the front door's tests, holds
  an issue's transaction open for the test of an invite waiting on it, holds a sign-in request's
  transaction open (`requestingHeld`) for the tests of an invite or a second request waiting on it,
  and counts the sessions waiting behind it; `RequestedLinks` keeps every `SignInLinkRequested` whose
  transaction committed, and answers the latest in an account (`latestIn`) or for a person
  (`latestFor`), or all of a person's (`allFor`); `SweptRows` inserts links and sessions with any
  timestamps, through the repositories, and answers which of them are left, for the sweeps' tests.
- The sweeps' tests are `@Isolated`: each sweep deletes across the whole table, so it would take rows
  another test made dead on purpose.
- `DeclaredTestPermissions` declares the test module's permissions (`TestPermissions`): three for roles
  and one for each kind of actor, and opens two of the three role permissions to agents. The gate's
  tests import it beside `IdentityFixtures`; other tests see only what the modules declare.
- `SessionBuilder.signedIn(person)` signs in the real way (a requested link, issued through
  `IdentityApi.issueLink`, then `SessionStore.signIn`) and answers a `Consumer<HttpHeaders>` that sets
  the `lume_session` cookie, for `RestTestClient`: `.headers(signedIn.signedIn(owner))`. `signIn(person)`
  answers the session's token instead, for a test that sends it itself, as the cookie (`withCookie`) or
  as `Authorization: Bearer`. `aLiveLink(person, purpose)` is an issued link and its token, for signing
  in through the use case; `issueAgain(link)` issues it again, leaving the old token with no link;
  `sessionOf(token)` reads the session back.
- `LinkRows.signingInHeld` holds a sign-in's transaction open, for the test of two simultaneous
  sign-ins with one token; `signingOutHeld` and `touchingHeld` hold a sign-out's or a touch's, for
  the tests of a touch and a sign-out, or two touches, waiting on each other; `changingLanguageHeld`
  holds a language change's, for the test of two changes waiting on each other.
- `AdminKey` holds the fixed test admin key, `lume-test-admin-key`, its header, and its hash, which
  the test configuration sets as `lume.admin.api-key-hash`. `AdminCallController` answers the call it sees
  at `/admin/fixture/call`, for the admin chain's tests. `AgentCallController` answers it at
  `/oauth/fixture/call` and `/.well-known/fixture/call`, for the agents' chain's tests
  (`AgentChainTest`, `AgentCorsTest`, `SecurityHeadersTest`). No fixture answers `/mcp`: the chain's
  tests call the real MCP server, through `McpTest`, and see the agent's actor through
  `platform`'s fixture tool `account_add_widget` (`TestTools`), with `DeclaredTestPermissions`.

## OAuth and agents

```mermaid
classDiagram
  class AgentBuilder {
    <<test fixture>>
    +aClient(kind, redirectUris, name) OAuthClient @OutsideAccount
    +aPendingAuthorization(client, redirectUri, verifier, state, fetched) PendingAuthorization
    +aConnection(@InAccount account, person TestPerson, client) TestAgent
    +connected(agent TestAgent) Consumer~HttpHeaders~
    +endConnection(agent TestAgent, reason)
  }
  class TestAgent {
    +Connection connection
    +OAuthClient client
    +OAuthTokenValue access
    +OAuthTokenValue refresh
  }
  class PendingAuthorization {
    +Authorization authorization
    +CodeVerifier verifier
  }
  class Pkce {
    <<object>>
    +aVerifier() CodeVerifier
    +challengeOf(verifier) CodeChallenge
  }
  class OAuthAgent {
    <<test fixture>>
    +connect(challenge)
    +queryOf(uri)$ Map
    +String? clientId
    +String? accessToken
  }
  class FakeClientMetadataFetcher {
    <<test fake>>
    +serve(url, document)
    +fail(url)
    +fetchesOf(url) Int
  }
  AgentBuilder ..> TestAgent
  AgentBuilder ..> OAuthClientRepository : insert
  ClientRows ..> OAuthClientRepository
  AuthorizationRows ..> AuthorizationRepository
  ConnectionRows ..> ConnectionRepository
  OAuthTokenRows ..> OAuthTokenRepository
  AgentBuilder ..> PendingAuthorization
  AgentBuilder ..> AuthorizationStore : start, approve, redeem, the real way
  AgentBuilder ..> Pkce
  FakeClientMetadataFetcher ..|> ClientMetadataFetcher
  OAuthAgent ..> Pkce
```

- `aClient()` takes every argument with a default: a registered client named `Test agent`, redirecting
  to `https://agent.example/callback`. A `METADATA_DOCUMENT` one gets a random URL under
  `https://agent.example/`.
- `aPendingAuthorization(client)` starts one the real way, through `AuthorizationStore.start`, for a
  client already saved, such as `aClient()`, with no document, and no `state` unless given: the redirect URI is the
  client's first unless given, and the verifier a new one, `Pkce.aVerifier()`, unless given. With
  `fetched`, the client is one the resolver just fetched, not yet saved, built with
  `OAuthClient.fromDocument`, and the authorization carries its document. It
  answers the authorization and its verifier. `Pkce.challengeOf(verifier)` is the verifier's S256
  challenge, as an agent makes it, for tests that send `/oauth/authorize` themselves.
- `ClientRows` calls `OAuthClientRepository` outside any account, for its own test; `AuthorizationRows`
  calls `AuthorizationRepository` the same way, for its own. `ConnectionRows` calls
  `ConnectionRepository` for its own test: it inserts and updates a connection inside a command in its
  account, through `InCommand`, so the history trigger records it; reads it in an account; and reads it
  across accounts outside any. `OAuthTokenRows` calls `OAuthTokenRepository` outside any account, for
  its own test.
- `aConnection(account, person, client)` connects an agent the real way: a pending authorization,
  approved by `AuthorizationStore.approve` in the account, and its code redeemed, so the connection
  holds a live pair of tokens. It answers a `TestAgent`: the connection, its client, its access token
  and its refresh token. `connected(agent)` sets `Authorization: Bearer` with its access token, for
  `RestTestClient` against `/mcp`; `platform`'s MCP tests take the same access token as their bearer.
  These are the only fixtures that connect an agent without OAuth's endpoints.
- `FakeClientMetadataFetcher` replaces `HttpClientMetadataFetcher` in every test but the adapter's
  own: a test serves a document at a URL, or makes it fail, and counts the fetches, to check a
  document is kept a day.
- `HttpClientMetadataFetcherTest` checks the adapter against WireMock over https on its own port,
  with a certificate for `agent.test` (`tls/agent-test.p12`, which the client trusts). Its resolver
  answers WireMock's loopback address for any host and records what it was asked; its address check
  lets that address through, or is `RefusedAddresses`' own for the tests of refused addresses, which
  serve a real document there so only the check can stop the fetch. It checks a redirect, a slow
  answer, one trickling in past 5 seconds, a body over 5 KB, that the host is resolved once and the
  address checked is the one connected to, that TLS is checked against the URL's host, and that a
  host answering one good address and one refused is refused. `RefusedAddressesTest` checks every
  refused range at its edges in its plain form and, for IPv4, as IPv4-mapped (`::ffff:a.b.c.d`) and
  IPv4-compatible IPv6, and public addresses on each side.
- `SweptRows` also inserts authorizations, tokens, connections and clients with any timestamps, for
  `OAuthSweep`'s tests, which are `@Isolated` like the other sweeps'. One checks no token is left
  without its connection after the sweep, a purged account's included; one that a connection's latest
  refresh token survives `deleteExpired` past its expiry; one that a deleted connection's change rows,
  the old ones and those its deletion wrote, are gone through `ChangeHistory.erase`, while the
  command's own log entry stays.
- The OAuth endpoints' tests are written from the RFCs' rules, one test each: a code used twice ends
  its connection; a refresh token used twice ends it; a refresh token's secret sent with `lume_at_`,
  and an access token's with `lume_rt_`, are each refused; revoking an expired, rotated or unknown
  token answers 200 and leaves the connection, and revoking a live one ends it; an unknown
  `client_id` at the token endpoint is `invalid_client`, and another known client's is
  `invalid_grant`; a registration over the limit is 429 `temporarily_unavailable` with
  `Retry-After`, and so is a refresh over its connection's limit, while another connection's refresh
  from the same address passes; an error sent to a redirect URI that has a query keeps it; a verifier that doesn't meet the challenge, a
  redirect URI that doesn't match, another client's code, an expired code, a `plain` challenge
  method, and a `resource` naming another server are each refused; a rotated refresh token sent again
  within 10 seconds is refused and its connection stays, and after 10 seconds it ends the connection; a loopback redirect matches on any
  port and an `https` one only exactly.
- `AgentConnectsTest` connects with the MCP Java SDK's own clients, through every step from the 401 to
  a tool call, as an agent would: on the 2026-07-28 revision (`HttpClientMcpTransport`) and the
  earlier ones (`HttpClientStreamableHttpTransport`), each given only `<issuer>/mcp`, once as a
  registered client and once as one named by its metadata document, which `FakeClientMetadataFetcher`
  serves; each then lists the tools and calls `account_get_account`, which answers the account
  (`account`'s `AccountBuilder`). The SDK has no OAuth client, so `OAuthAgent` plays the agent's
  OAuth part, from the RFCs, inside the client's 401 hook (`authorizationErrorHandler`): it reads
  `resource_metadata` from `WWW-Authenticate`, fetches the protected resource's metadata, checking
  its `resource` is the `/mcp` address it was given, then the authorization server's; it registers,
  or, given a document, checks the server supports one and names it; sends `/oauth/authorize` with a PKCE challenge, a `state`
  and the `resource`, and exchanges the code; the client's request customizer then sends its access
  token. The test plays Console between the two: from the connect page's address it reads the
  authorization, signs the owner in, reads it and allows it, and hands `OAuthAgent` the redirect,
  whose `state` and `iss` it checks. It connects once: a second 401 fails the test, so a token
  that works only for one request can't pass by connecting again. A real client needs the issuer to be the server's address, so
  the test starts its own context on a free loopback port, with `lume.oauth.issuer` set to it.
