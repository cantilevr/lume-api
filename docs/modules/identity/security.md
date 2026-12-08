# identity: security

Spring Security's filters, in `adapter/security/`: the only code that reads credentials. They turn them
into the actor, set in the security context as `platform`'s `ActorAuthentication`, and `platform`'s
`CallFilter` then binds `CurrentCall`. `SecurityConfig`'s chains are the API's only ones.
Spring Security's own anonymous authentication may stay on: `CallFilter` reads it as `AnonymousActor`.
Any other `Authentication` is answered 500.

```mermaid
classDiagram
  class ApiKeyFilter {
    +doFilter(request, response, chain)
  }
  class SessionFilter {
    +doFilter(request, response, chain)
  }
  class StrayApiKeyFilter {
    +doFilter(request, response, chain)
  }
  class ApiKeyHash {
    <<configuration>>
    +matches(key) Boolean
  }
  class AllowedOrigin {
    <<configuration>>
    +value String
  }
  class SecurityConfig {
    +adminChain(http, hash) SecurityFilterChain
    +everythingElseChain(http, reader, store, cookie, clock) SecurityFilterChain
  }
  class SessionCookie {
    <<configuration>>
    +opened(token) String
    +cleared() String
    +valueOf(request) String?
  }
  ApiKeyFilter ..> ApiKeyHash
  SessionFilter ..> SessionReader : the active session
  SessionFilter ..> SessionStore : touch, at most hourly
  SessionFilter ..> SessionCookie : reads, refreshes
  SecurityConfig ..> ApiKeyFilter
  SecurityConfig ..> StrayApiKeyFilter
  SecurityConfig ..> SessionFilter
  SecurityConfig ..> AllowedOrigin : CORS
```

| Credentials | Filter | Actor |
|---|---|---|
| `Lume-Api-Key`, on `/admin/...` | `ApiKeyFilter`, comparing its SHA-256 hash with `ApiKeyHash` | `AdminActor` |
| The `lume_session` cookie, or `Authorization: Bearer` | `SessionFilter`, finding the active session by the token's hash | `PersonActor`, with its person and session |
| `Lume-Api-Key`, anywhere else | `StrayApiKeyFilter`, refusing it with a 401, `auth.required` | None |
| None | | `AnonymousActor` |

- `SecurityConfig` sets two chains: `/admin/...` takes only the key, and everything else takes a session
  or nothing. On `/admin/...` a missing or wrong key is refused with a 401, `auth.required`, and a
  session is ignored; anywhere else, a request sending `Lume-Api-Key` is refused the same way, whatever
  the key. Both chains are stateless, with no CSRF, login or logout. The filters are built by
  `SecurityConfig`, not declared as components, so they aren't also servlet filters on every
  request. It also sets CORS, on everything else only, so no browser origin can call `/admin/...`,
  and the security headers, on both chains:

  | CORS | Value |
  |---|---|
  | Allowed origin | `lume.web.allowed-origin` only |
  | Credentials | Allowed, so the session cookie is sent |
  | Methods | `GET`, `POST`, `PUT`, `PATCH`, `DELETE` |
  | Request headers | `Content-Type`, `Idempotency-Key` |
  | Exposed response headers | `Lume-Trace-Id`, `Retry-After` |
  | Preflight cached | 10 minutes |

  A request, or a preflight, from any other origin, or a preflight for a method outside the table, or
  sending only headers outside it, is refused with Spring's own 403, whose body isn't a problem
  details response: a browser doesn't let the page read it. A preflight sending some headers outside
  the table is answered with only the table's, so the browser doesn't send the request. The
  management port runs the everything-else chain too; its probes and scrapes send no `Origin`.

  | Header | Value |
  |---|---|
  | `X-Content-Type-Options` | `nosniff` |
  | `X-Frame-Options` | `DENY` |
  | `Cache-Control` | `no-store` |
  | `Referrer-Policy` | `no-referrer` |
  | `Content-Security-Policy` | `default-src 'none'; frame-ancestors 'none'` |

  These are the only ones: Spring's other defaults are off. `Cache-Control` replaces whatever a
  controller sets, so no answer is ever kept by a browser or a cache. HSTS is sent by Cloudflare, for the
  domain.
- Credentials that don't work are refused with a 401, `auth.required`, never treated as anonymous.
- `SessionFilter` runs after `StrayApiKeyFilter`. It takes the `lume_session` cookie, or else
  `Authorization: Bearer` (the scheme in any case); a value that isn't a token's form, or whose
  session isn't active, is refused with a 401, `auth.required`. When the refused token came as the
  cookie, the answer also clears it, since the browser can't: otherwise a dead cookie would refuse
  every request, signing in included, until it expired. When the session's touch is due (`isTouchDue`), it touches it
  through `SessionStore`, at most once an hour, and when that recorded the use and the token came as
  the cookie, it sets the cookie again for 30 days; a Bearer request gets no cookie. The touch writes
  to `session`, which belongs to no account, so it's not a command. `SessionCookie`, from
  `lume.web.cookie-domain`, writes and reads the cookie for the filter and the controller.
- `AllowedOrigin` comes from `lume.web.allowed-origin`, Console's origin. The API doesn't start
  unless it's one origin: `http` or `https`, a lowercase host and an optional port, with no path, so
  not `*`, a bare host or a list.
- `ApiKeyHash` comes from `lume.admin.api-key-hash`: the key's SHA-256, in lowercase hex, from the
  environment, through `lume-infra`. The API doesn't start when it's missing or isn't 64 lowercase hex
  characters. A sent key matches when the SHA-256 of its UTF-8 bytes equals it, compared in constant
  time with `MessageDigest.isEqual`.
