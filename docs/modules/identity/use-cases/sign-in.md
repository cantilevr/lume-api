# Sign in

## What it does

The client sends the token from a link. If it belongs to a live link, the link is marked used and a
session is opened for its person, keeping the browser it came from. The answer sets the session
cookie. A lost answer can't be retried: the link is used, and the person asks for a new one.

## Who

`identity:sessions:open`, held by the `AnonymousActor`.

## The endpoint

`POST /identity/sessions`, with `token`. It answers 204, setting the `lume_session` cookie.

## The command

Outside any account: neither claimed nor logged.

```mermaid
classDiagram
  class SignIn {
    <<CommandUseCase>>
    +permission SESSIONS_OPEN
    +execute(Command) OpenedSession
  }
  class SignIn_Command {
    +Token token
    +String userAgent
  }
  class OpenedSession {
    +Token token
    +Instant expiresAt
  }
  class SessionStore_Opened {
    +Token token
    +Instant expiresAt
  }
  SessionStore ..> SessionStore_Opened
  SignIn ..> SignIn_Command
  SignIn ..> OpenedSession
  SignIn --> SessionStore
```

## Refusals

| Status | Code | When |
|---|---|---|
| 401 | `identity.link.invalid` | The token isn't a token's form, 43 base64url characters |
| 401 | `identity.link.invalid` | No link has that token |
| 401 | `identity.link.invalid` | The link is requested only |
| 401 | `identity.link.invalid` | The link was used |
| 401 | `identity.link.invalid` | The link was cancelled |
| 401 | `identity.link.invalid` | The link expired |

| 401 | `identity.link.invalid` | Another sign-in with the token used the link first |

All of them get the same answer, an `Unauthenticated` refusal, so the client can't tell them apart.

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Client
  participant Ctl as IdentityController
  participant D as Dispatcher
  participant UC as SignIn
  participant St as SessionStore
  participant TM as LumeTransactionManager
  participant Repo as Repositories
  C->>Ctl: POST /identity/sessions, with the token
  Ctl->>D: send(SignIn.Command), with the request's user agent
  D->>D: allows AnonymousActor identity:sessions:open
  D->>UC: execute(command), not claimed
  UC->>St: signIn(token, userAgent)
  St->>TM: open the transaction, outside any account
  St->>Repo: findByTokenHash(the token's hash)
  alt no such link
    St-->>Ctl: Refused, identity.link.invalid
  end
  St->>St: link.use(now), refusing a link that isn't live
  St->>Repo: update(link), where the version matches
  alt another sign-in updated it first
    St-->>Ctl: Refused, identity.link.invalid
  end
  St->>St: a new Token, and Session.open(person, its hash, userAgent, now)
  St->>Repo: insert(session)
  St->>TM: commit
  St-->>UC: Opened, the session's token and expiry
  UC-->>D: OpenedSession
  D-->>Ctl: OpenedSession
  Ctl-->>C: 204, Set-Cookie lume_session
```
