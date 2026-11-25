# Authentication

Who is calling the API, and how they prove it: actors, sessions, magic links and the admin key.

Before a request reaches a controller, the API turns its credentials into exactly one actor. The
permission check, the command log and the use cases only ever ask which actor it is.

| Kind | Is | Comes with |
|---|---|---|
| Person | Someone signed in with their own session. Holds what their roles grant, and a short list of their own | Foundation |
| Device | A shared device signed in for a venue, and the person whose PIN is entered on it, if any | Floor release |
| Admin | lume, through the admin client's API key. Holds the admin permissions, and nothing else | Foundation |
| Anonymous | Anyone with no credentials: a guest ordering at a table, a wine buyer, someone signing in. Holds the open permissions | Foundation |
| Guest | A guest signed in with a guest session. Holds the open permissions, and their own | Restaurant apps release |
| System | lume itself, running a job on schedule. Holds only the permissions jobs need | Foundation |

Spring Security's filter chain turns credentials into the actor, and handles CORS, the security
headers and the split between `/admin/...` and everything else. Its own permission features are not
used: permissions are checked as in `permissions.md`.

Every token, whether a session's, a link's or the admin key, is kept only as its SHA-256 hash, so
reading the database or a backup signs nobody in.

## Sessions

- A session is an opaque token stored in Postgres, not a JWT, so it can be ended at once.
- A browser client carries it in an `HttpOnly`, `SameSite=Lax` cookie the API sets when you sign in. The API
  accepts cookies only from `app.<domain>`, through CORS. The phone apps send it as
  `Authorization: Bearer`.
- A session keeps the browser or app it was started from (its user agent), as well as when it began.
- Credentials that don't work (a session that ended, expired or never existed, or a wrong key) are
  refused with a 401, `auth.required`, never treated as anonymous.
- The cookie, `lume_session`, lasts 30 days, refreshed whenever the session is recorded as used, so
  the cookie and the session expire together.
- A session ends after 30 days without use, or when its person signs out. The API records when it was
  last used, at most once an hour.
- Removing a member or changing their role takes effect on their next request, since memberships are
  read on every one.

```mermaid
stateDiagram-v2
  [*] --> Active: signed in
  Active --> Ended: signed out
  Active --> Ended: 30 days without use
  Ended --> [*]: deleted 30 days later
```

## Magic links

- A link works once, and a new link cancels the person's previous one.
- A sign-in link lasts 15 minutes; an invite lasts 7 days.

```mermaid
stateDiagram-v2
  [*] --> Live: issued
  Live --> Used: signed in with
  Live --> Cancelled: a newer link is issued
  Live --> Expired: 15 minutes pass, or 7 days for an invite
  Used --> [*]: deleted a day later
  Cancelled --> [*]: deleted a day later
  Expired --> [*]: deleted a day later
```

- The link opens the web client's sign-in page with the token in its fragment,
  `app.<domain>/sign-in#token=...`. The web client sends the token to the API, which answers with the session cookie. The token never reaches
  a server log, and a mail scanner opening the link does not use it up.
- Asking for a link with an unknown email is refused as a field error on the email,
  `identity.email.unknown`.
- An email gets at most one link a minute. Asking again sooner answers 429, with `Retry-After`.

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
  alt no account has the email
    Id-->>BO: 422, identity.email.unknown on the email field
  else a link was sent in the last minute
    Id-->>BO: 429, with Retry-After
  end
  Id->>Id: publish SignInLinkRequested, with the person's id
  Id-->>BO: accepted
  Id-)Ntf: SignInLinkRequested, after the commit
  Ntf->>Id: IdentityApi.issueLink(person), in notification's transaction
  Id-->>Ntf: the token. The previous link is cancelled, the new one stored as a hash
  Ntf->>R: the email, linking to the web client with the token in the fragment
  R->>Owner: the email
  Owner->>BO: opens the link
  BO->>Id: sends the token
  Id->>Id: find the link by the token's hash. Live: mark it used, open a session
  Id-->>BO: the session cookie
```

## The admin key

- The admin client sends one API key, in `X-Api-Key`. The API holds only its hash, as a secret in the
  cluster, given through `lume-infra`.
- `/admin/...` accepts only the key, and the key opens nothing else.
- A leaked key is replaced by generating a new one, changing the secret and redeploying.
