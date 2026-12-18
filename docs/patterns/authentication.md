# Authentication

Who is calling the API, and how they prove it: actors, sessions, magic links, agents and the admin
key.

Before a request reaches a controller, the API turns its credentials into exactly one actor. The
permission check, the command log and the use cases only ever ask which actor it is.

| Kind | Is | Comes with |
|---|---|---|
| Person | Someone signed in with their own session. Holds what their roles grant, a short list of their own, and the open permissions | Foundation |
| Agent | A customer's own AI agent, connected by a person to one account through OAuth, calling `/mcp` with its access token. Holds what the person's role grants there, among the permissions open to agents, while the role still grants `identity:agents:connect` | Cellar release, Agents |
| Device | A shared device signed in for a venue, and the person whose PIN is entered on it, if any | Floor release |
| Admin | lume, through the admin client's API key. Holds the admin permissions, and nothing else | Foundation |
| Anonymous | Anyone with no credentials: a guest ordering at a table, a wine buyer, someone signing in. Holds the open permissions | Foundation |
| Guest | A guest signed in with a guest session. Holds the open permissions, and their own | Restaurant apps release |
| System | lume itself, running a job on schedule. Holds only the permissions jobs need | Foundation |

Spring Security's filter chain turns credentials into the actor, and handles CORS, the security
headers and the split between `/admin/...`, the agents' paths, and everything else. Its own permission features are not
used: permissions are checked as in `permissions.md`.

Every token, whether a session's, a link's, an agent's, an authorization code or the admin key, is
kept only as its SHA-256 hash, so reading the database or a backup signs nobody in. The one exception
is an agent's authorization code in Allow an authorization's stored result, kept so a retry gets the same
answer: it's useless without the agent's PKCE verifier, works once, and dies after a minute.

## Sessions

- A session is an opaque token stored in Postgres, not a JWT, so it can be ended at once.
- A browser client carries it in an `HttpOnly`, `SameSite=Lax` cookie the API sets when you sign in. The API
  accepts cookies only from `lume.web.allowed-origin`, `https://console.lumeserve.com` in production,
  through CORS. The phone apps send it as
  `Authorization: Bearer`.
- A session keeps the browser or app it was started from (its user agent, cut to 512 characters, and
  empty when the request sent none), as well as when it began.
- Credentials that don't work (a session that ended, expired or never existed, or a wrong key) are
  refused with a 401, `auth.required`, never treated as anonymous.
- The cookie, `lume_session`, lasts 30 days, refreshed whenever the session is recorded as used, so
  the cookie and the session expire together. A request that sent the token as `Authorization: Bearer`
  gets no cookie.
- A session ends after 30 days without use, when its person signs out, or when the browser holding
  it signs in again. The API records when it was
  last used, at most once an hour.
- Removing a member or changing their role takes effect on their next request, since memberships are
  read on every one.

```mermaid
stateDiagram-v2
  [*] --> Active: signed in
  Active --> Ended: signed out
  Active --> Ended: 30 days without use
  Active --> Ended: signed in again from its browser
  Ended --> [*]: deleted 30 days later
```

## Magic links

- A link is created when it's asked for, by asking or by an invite, as a *requested* link with no
  token yet. Creating it cancels the person's previous link.
- `notification` then issues it, as it sends the email: the token is made, only its hash is stored,
  and the token goes into the email and nowhere else. A requested link can't be used.
- An issued link works once. A sign-in link lasts 15 minutes from being issued; an invite, 7 days.

```mermaid
stateDiagram-v2
  [*] --> Requested: asked for, or invited
  Requested --> Live: issued, as the email is sent
  Requested --> Cancelled: a newer link is asked for
  Live --> Used: signed in with
  Live --> Cancelled: a newer link is asked for
  Live --> Expired: 15 minutes pass, or 7 days for an invite
  Used --> [*]: deleted a day later
  Cancelled --> [*]: deleted a day later
  Expired --> [*]: deleted a day later
```

- The link opens the web client's sign-in page with the token in its fragment,
  `console.lumeserve.com/sign-in#token=...`; a link asked for from Console's connect page carries the
  pending authorization's id in the query, `/sign-in?authorization=<id>#token=...`, to return to it. The web client sends the token to the API, which answers with the
  session cookie. The token never reaches a server log, and a mail scanner opening the link does not
  use it up.
- Asking for a link with an unknown email is refused as a field error on the email,
  `identity.email.unknown`.
- An email can ask for a sign-in link at most once a minute, measured from its latest sign-in link's
  creation, under a lock on the person with the email so simultaneous requests queue. Asking again sooner answers 429,
  `identity.link.too_soon`, with `Retry-After`. Invite links don't count.

```mermaid
sequenceDiagram
  autonumber
  actor Owner
  participant BO as Web client
  participant Id as identity
  participant Ntf as notification
  participant R as Resend
  Owner->>BO: types their email
  BO->>Id: asks for a link
  Id->>Id: lock the person with the email
  alt no person has the email
    Id-->>BO: 422, identity.email.unknown on the email field
  else a sign-in link was asked for in the last minute
    Id-->>BO: 429, with Retry-After
  end
  Id->>Id: cancel every open link, an invite's too, create a requested one, publish SignInLinkRequested with its id
  Id-->>BO: 202, accepted
  Id-)Ntf: SignInLinkRequested, after the commit
  Ntf->>Id: IdentityApi.issueLink(link)
  Id-->>Ntf: the token, its hash now stored on the link
  Ntf->>R: the email, linking to the web client with the token in the fragment
  R->>Owner: the email
  Owner->>BO: opens the link
  BO->>Id: sends the token
  Id->>Id: find the link by the token's hash. Live: mark it used, open a session
  Id-->>BO: the session cookie
```

## Agents

An agent connects the way OAuth 2.1 has any client connect, as the MCP specification's authorization
asks: lume is both the authorization server and the protected resource, `/mcp`. The details are in
`modules/identity/`.

```mermaid
sequenceDiagram
  autonumber
  participant A as Agent
  participant API as lume-api
  participant C as Console
  actor P as Person
  A->>API: POST /mcp, no token
  API-->>A: 401, WWW-Authenticate with the resource metadata
  A->>API: the two metadata documents, then registers, or names its metadata document
  A->>API: GET /oauth/authorize, with PKCE, in the person's browser
  API-->>C: 302 to the connect page, with the pending authorization
  C->>P: sign in if needed, pick the account, Allow or Cancel
  P->>C: Allow
  C->>API: connect, in the account
  API-->>C: the redirect URI, with a one-use code
  C-->>A: the browser follows it
  A->>API: POST /oauth/token, the code and the verifier
  API-->>A: an access token for an hour, a refresh token for 30 days
  A->>API: POST /mcp, Bearer lume_at_...
```

- Clients are public: they hold no secret, and prove each exchange with PKCE (S256 only). A client is
  named by its client ID metadata document's URL, which lume fetches, or registers itself (dynamic
  client registration). Redirect URIs are `https`, or `http` on a loopback host, matched exactly
  except for a loopback's port.
- A person connects an agent in one account, through Console, when their role there grants
  `identity:agents:connect`. Each time they allow one, a connection opens: the agent's actor is
  `AgentActor`, with the person, the account, the connection and the client.
- Tokens are opaque, like sessions, so a connection can be ended at once: an access token, `lume_at_`
  and 43 characters, lasts an hour; a refresh token, `lume_rt_` and 43, 30 days, and is rotated on
  every use. A code used twice ends the connection, and so does a refresh token used again more than
10 seconds after its rotation, since someone else holds it; within the 10 seconds it's only refused,
for an agent that sent two refreshes at once.
- An agent's token opens only `/mcp`. A session never reaches `/mcp`.

```mermaid
stateDiagram-v2
  [*] --> Allowed: the person allows it in Console
  Allowed --> Active: the agent exchanges its code
  Allowed --> Ended: disconnected, or its code used twice
  Allowed --> [*]: never exchanged, deleted 30 days after it was made
  Active --> Ended: disconnected in Console
  Active --> Ended: the agent revokes a live token
  Active --> Ended: a code used twice, or a refresh token used again 10 seconds after its rotation
  Active --> Ended: the person no longer may connect agents, at the next refresh
  Active --> Inactive: its latest refresh token expires, 30 days without a refresh
  Ended --> [*]: deleted 30 days after it ended, with its tokens and change rows
  Inactive --> [*]: deleted 30 days after it went inactive, with its tokens and change rows
```

A connection keeps its latest refresh token while it lasts, so "never exchanged" and "inactive" are
read from it: an access token, or a rotated refresh token, is deleted a day after it expires.

## The admin key

- The admin client sends one API key, in `Lume-Api-Key`. The API holds only its hash, as a secret in the
  cluster, given through `lume-infra`.
- `/admin/...` accepts only the key, and the key opens nothing else.
- A leaked key is replaced by generating a new one, changing the secret and redeploying.
