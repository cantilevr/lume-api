# Authentication

Who is calling the API, and how they prove it: actors, sessions, magic links and the admin key.

Before a request reaches a controller, the API turns its credentials into exactly one actor. The
permission check, the command log and the use cases only ever ask which actor it is.

| Kind | Is | Comes with |
|---|---|---|
| Person | Someone signed in with their own session | Foundation |
| Device | A shared device signed in for a venue, and the person whose PIN is entered on it, if any | Floor release |
| Admin | lume, through `lume-cli`'s API key | Foundation |
| Anonymous | Anyone with no credentials: a guest at a table in `lume-guest`, a wine buyer, someone signing in. Holds the open permissions | Foundation |
| Guest | A guest signed in to a restaurant's app. Holds the open permissions, and their own | Restaurant apps release |
| System | lume itself, running a job on schedule. Holds only the permissions jobs need | Foundation |

Spring Security's filter chain turns credentials into the actor, and handles CORS, the security
headers and the split between `/admin/...` and everything else. Its own permission features are not
used: permissions are checked as in `permissions.md`.

Every token, whether a session's, a link's or the admin key, is kept only as its SHA-256 hash, so
reading the database or a backup signs nobody in.

## Sessions

- A session is an opaque token stored in Postgres, not a JWT, so it can be ended at once.
- Backoffice carries it in an `HttpOnly`, `SameSite=Lax` cookie the API sets when you sign in. The API
  accepts cookies only from `app.<domain>`, through CORS. The phone apps send it as
  `Authorization: Bearer`.
- A session keeps the browser or app it was started from (its user agent), as well as when it began.
- A session ends after 30 days without use, or when its person signs out. The API records when it was
  last used, at most once an hour.
- Removing a member or changing their role takes effect on their next request, since memberships are
  read on every one.

## Magic links

- A link works once, and a new link cancels the person's previous one.
- A sign-in link lasts 15 minutes; an invite lasts 7 days.
- The link opens Backoffice with the token in its fragment, `app.<domain>/sign-in#token=...`.
  Backoffice sends the token to the API, which answers with the session cookie. The token never reaches
  a server log, and a mail scanner opening the link does not use it up.
- Asking for a link with an unknown email answers that no account has it.
- An email gets at most one link a minute. Asking again sooner answers 429, with `Retry-After`.

## The admin key

- `lume-cli` sends one API key, in `X-Api-Key`. The API holds only its hash, as a secret in the
  cluster, given through `lume-infra`.
- `/admin/...` accepts only the key, and the key opens nothing else.
- A leaked key is replaced by generating a new one, changing the secret and redeploying.
