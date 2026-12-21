# Ask for a sign-in link

## What it does

Someone asks to sign in by email. If a person has that email, each of their open links, an invite's
too, is cancelled and a new sign-in link is requested: `SignInLinkRequested` is published, and
`notification` issues it and sends it. Cancelling every open link, not only a live one, keeps one
requested but never issued, or expired, from being issued later beside the new one. An unknown email is
refused. An email can ask for a sign-in link at most once a minute; invite links don't count.

Asked from Console's connect page, the request names the pending authorization the person was
answering, so the email's link brings them back to it once signed in, in whatever tab or browser opens
it. The id is only carried into the link: the API doesn't look it up, and Console's connect page says
when the authorization is no longer pending.

## Who

`identity:sign-in-links:request`, held by the `AnonymousActor`.

## The endpoint

`POST /identity/sign-in-links`, with `email` and, optionally, `authorization`, a UUID. It answers 202: accepted, the email is on its way.

## The command

Outside any account: neither claimed nor logged.

```mermaid
classDiagram
  class RequestSignInLink {
    <<CommandUseCase>>
    +permission SIGN_IN_LINKS_REQUEST
    +execute(Command)
  }
  class RequestSignInLink_Command {
    +Email email
    +AuthorizationId? authorization
  }
  RequestSignInLink ..> RequestSignInLink_Command
  RequestSignInLink --> PersonStore
```

## Refusals

| Status | Code | When |
|---|---|---|
| 422 | `request.invalid`, field `email`: `email.invalid` | Not a valid address |
| 400 | `request.field.malformed`, field `authorization` | An `authorization` that isn't a UUID |
| 422 | `request.invalid`, field `email`: `identity.email.unknown` | No person has that email |
| 429 | `identity.link.too_soon`, with `Retry-After` | A sign-in link was asked for this email less than a minute ago |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Client
  participant Ctl as IdentityController
  participant D as Dispatcher
  participant G as PermissionGate
  participant UC as RequestSignInLink
  participant St as PersonStore
  participant TM as LumeTransactionManager
  participant Repo as Repositories
  participant E as EventPublisher
  C->>Ctl: POST /identity/sign-in-links
  Ctl->>D: send(RequestSignInLink.Command)
  D->>G: allows(AnonymousActor, no account, identity:sign-in-links:request)
  G-->>D: yes, one of its own
  D->>UC: execute(command), not claimed
  UC->>St: requestSignInLink(email, authorization)
  St->>TM: open the transaction, outside any account
  St->>Repo: lockByEmail(email), select ... for update, held until commit
  alt no such person
    St-->>Ctl: Invalid, field email: identity.email.unknown
  end
  St->>Repo: lockLinksOf(person), select ... for update
  St->>St: now, read once the locks are held
  St->>St: the latest sign-in link, and the open ones
  alt the latest sign-in link was created under a minute ago
    St-->>Ctl: TryLater, identity.link.too_soon, with the seconds left
  end
  St->>St: cancel each open link, and MagicLink.request(person, SIGN_IN, now)
  St->>Repo: update the cancelled links, insert the new one
  St->>E: publish SignInLinkRequested(person, link, SIGN_IN, no account, the authorization if sent)
  St->>TM: commit
  UC-->>D: done
  D-->>Ctl: done
  Ctl-->>C: 202
```

After the commit, `notification` issues the link and sends the email; that flow is in `notification`'s
docs.
