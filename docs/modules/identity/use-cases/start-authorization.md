# Start an authorization

## What it does

An agent sends the person's browser to `/oauth/authorize`, to ask to connect. lume checks the
request, keeps it as a pending authorization for 10 minutes, and sends the browser to Console's
connect page, where the person signs in if they must, picks the account and allows or cancels. A
client named by its metadata document's URL is fetched first, unless lume keeps a copy fetched under a
day ago. Nothing about the client is saved here, since anyone may call this address: a fetched
document travels on the authorization, and the client is saved only when a person connects it.

Until the client and its redirect URI are known good, a problem can't go back to the agent, since the
redirect URI may be anyone's: the browser goes to Console's connect page with the code, which says the
agent's request isn't valid. After that, a problem goes back to the agent, at its redirect URI, as
OAuth's error with its `state` (RFC 6749, 4.1.2.1).

## Who

`identity:authorizations:start`, held by the `AnonymousActor`. The browser may carry a session
cookie; this chain never reads it.

## The endpoint

`GET /oauth/authorize`, with `response_type`, `client_id`, `redirect_uri`, `code_challenge`,
`code_challenge_method`, and optionally `state` and `resource`; `scope` is ignored. `resource` is
optional, as decided, since not every agent sends it; when sent, it must be `<issuer>/mcp`. Redirect
URIs are `https`, or `http` on a loopback host, only, as decided for now. It always answers
302:

| To | When |
|---|---|
| `<connect-url>?authorization=<id>` | The request is good |
| `<connect-url>?error=<code>` | The client or its redirect URI isn't good |
| The redirect URI, with `error`, `state` and `iss` added | Anything else is wrong |

A parameter added to the redirect URI keeps any query it already has, joined with `&`.

A parameter sent more than once (RFC 6749, 3.1) is at fault as that parameter, and goes where its own
refusal goes, as decided: a `client_id` sent twice is unknown, a `resource` sent twice is
`invalid_target`. A `state` sent twice is `invalid_request`, and no `state` is sent back, since lume
can't tell which is the agent's. A parameter lume ignores, such as `scope`, may come any number of
times.

## The command

Outside any account: neither claimed nor logged.

```mermaid
classDiagram
  class StartAuthorization {
    <<CommandUseCase>>
    +permission AUTHORIZATIONS_START
    +execute(Command) AuthorizationStart
  }
  class StartAuthorization_Command {
    +String? clientId
    +String? redirectUri
    +String? responseType
    +String? codeChallenge
    +String? codeChallengeMethod
    +String? state
    +String? resource
    +Set~String~ duplicated
  }
  class AuthorizationStart {
    <<sealed>>
  }
  class Started {
    +AuthorizationId authorization
  }
  class ToConsole {
    +String code
  }
  class BackToClient {
    +RedirectUri redirectUri
    +String error
    +String? state
  }
  AuthorizationStart <|-- Started
  AuthorizationStart <|-- ToConsole
  AuthorizationStart <|-- BackToClient
  StartAuthorization ..> StartAuthorization_Command
  StartAuthorization ..> AuthorizationStart
  StartAuthorization --> ClientResolver
  StartAuthorization --> AuthorizationStore
  StartAuthorization --> OAuthIssuer
```

The command takes the parameters as sent, since which refusal goes where depends on how far they
check out: the use case builds each value type in turn and answers a redirect, never a refusal.
`duplicated` names the parameters sent more than once; the controller passes the first value of
each. The use case reads `<issuer>/mcp` from `OAuthIssuer`, and the controller the connect page and
`iss`.

## Refusals

None as errors: each is a redirect.

| Goes to | Code or `error` | When |
|---|---|---|
| Console | `identity.oauth_client.unknown` | No `client_id`, one sent twice, or one that's neither a URL nor a registered client's |
| Console | `identity.oauth_client.unreadable` | Its metadata document can't be fetched or read, and no copy under 30 days old is kept |
| Console | `identity.oauth_client.redirect_invalid` | No `redirect_uri`, one sent twice, or one the client doesn't list |
| The agent | `unsupported_response_type` | `response_type` isn't `code`, or is sent twice |
| The agent | `invalid_request` | No `code_challenge`, one that isn't S256's form, a `code_challenge_method` other than `S256` (none sent is `plain`, RFC 7636, 4.3, as decided), a `state` over 1,000 characters or with a character outside printable ASCII (`%x20-7E`), or any of these sent twice |
| The agent | `invalid_target` | A `resource` other than `<issuer>/mcp`, or more than one |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant B as Browser
  participant Ctl as OAuthController
  participant D as Dispatcher
  participant UC as StartAuthorization
  participant R as ClientResolver
  participant F as ClientMetadataFetcher
  participant St as AuthorizationStore
  participant Repo as Repositories
  B->>Ctl: GET /oauth/authorize, with the agent's parameters
  Ctl->>D: send(StartAuthorization.Command)
  D->>D: allows the actor identity:authorizations:start
  D->>UC: execute(command), not claimed
  UC->>R: resolve(clientId)
  alt a registered id
    R->>Repo: findByClientId, outside any account
  else a metadata document fetched over a day ago, or never
    R->>F: fetch(url), outside any transaction
    F-->>R: the document, or a failure
  end
  alt unknown, or unreadable with no recent copy
    UC-->>Ctl: ToConsole, identity.oauth_client.unknown or unreadable
    Ctl-->>B: 302 to the connect page, with the error
  end
  UC->>UC: RedirectUri.of(redirectUri), and client.accepts it
  alt missing or not the client's
    UC-->>Ctl: ToConsole, identity.oauth_client.redirect_invalid
    Ctl-->>B: 302 to the connect page, with the error
  end
  UC->>UC: response type, CodeChallenge.of, the method, state, resource
  alt any wrong
    UC-->>Ctl: BackToClient, with the error and state
    Ctl-->>B: 302 to the redirect URI, error, state and iss added to its query
  end
  UC->>St: start(resolved, redirectUri, challenge, state)
  St->>St: Authorization.start(request), pending for 10 minutes, with the client's identifier and name, and the document if fetched
  St->>Repo: insert(authorization), outside any account
  St-->>UC: the authorization
  UC-->>Ctl: Started(id)
  Ctl-->>B: 302 to the connect page, with the authorization's id
```

- The authorization's id in Console's address gives nothing away: only a signed-in person can read
  it, and answering it needs the right to connect agents in an account. The code that lets the agent
  connect goes only to the redirect URI, and only after the person allows it.
