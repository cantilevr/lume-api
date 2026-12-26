# Allow an authorization

## What it does

The person allows the agent, in the account they picked. The pending authorization is approved; its
client is saved, inserted or refreshed from the metadata document the authorization carries, or read
when it registered itself; a connection is opened for the person, the client and the account, with
the authorization's redirect URI; and a one-use code, valid a minute, is made. The answer is the address Console sends the browser to: the agent's redirect URI with the
code, its `state` and lume's issuer (RFC 9207), where the agent exchanges the code for its tokens.

## Who

`identity:agents:connect`, a role permission, which `OWNER` grants. Only a `PersonActor` can hold it
here: it isn't open to agents.

## The endpoint

`POST /accounts/{accountId}/identity/agents`, with `authorization`, and `Idempotency-Key`. It answers
201 with `redirectTo`.

## The command

`AllowAuthorization.Command : Command<AllowedAuthorization>, ForAccount`, claimed and logged under the account.
The person is the caller's.

```mermaid
classDiagram
  class AllowAuthorization {
    <<CommandUseCase>>
    +permission AGENTS_CONNECT
    +execute(Command) AllowedAuthorization
  }
  class AllowAuthorization_Command {
    +AccountId account
    +AuthorizationId authorization
    +PersonId person
  }
  class AllowedAuthorization {
    +ConnectionId connection
    +String redirectTo
  }
  AllowAuthorization ..> AllowAuthorization_Command
  AllowAuthorization ..> AllowedAuthorization
  AllowAuthorization --> AuthorizationStore
  AllowAuthorization --> OAuthIssuer
```

## Refusals

| Status | Code | When |
|---|---|---|
| 400 | `request.field.malformed`, field `authorization` | An `authorization` that isn't a UUID |
| 404 | `identity.authorization.not_found` | No such authorization |
| 422 | `identity.authorization.expired` | Its 10 minutes are up |
| 422 | `identity.authorization.answered` | It was allowed or cancelled already |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Console
  participant Ctl as AgentController
  participant D as Dispatcher
  participant UC as AllowAuthorization
  participant St as AuthorizationStore
  participant Repo as Repositories
  C->>Ctl: POST /accounts/{accountId}/identity/agents, the authorization, Idempotency-Key
  Ctl->>D: send(AllowAuthorization.Command), with the caller's person
  D->>D: identity:agents:connect in the account, the account open, claim the id
  D->>UC: execute(command)
  UC->>St: approve(account, authorization, person)
  St->>Repo: lock(authorization)
  alt none
    St-->>Ctl: NotFound, identity.authorization.not_found
  end
  alt the authorization carries a document
    St->>Repo: upsertDocument(the client built from the document, as fetched), insert on conflict of client_id do update, unless the saved one was fetched later
  else a registered client
    St->>Repo: lockByClientId
  end
  St->>St: client.use(now), Connection.open(account, person, client, redirectUri, now)
  St->>St: a new Token for the code, authorization.approve(connection, its hash, now)
  alt not pending
    St-->>Ctl: Refused, identity.authorization.expired or answered, rolling back the client
  end
  St->>Repo: update(client), insert(connection), update(authorization), in the account
  St-->>UC: Approved, the connection, the code, the authorization
  UC->>UC: redirectTo, the redirect URI with code, state and iss added to its query
  UC-->>D: AllowedAuthorization
  D->>D: store the result, done
  D-->>Ctl: AllowedAuthorization
  Ctl-->>C: 201, redirectTo
  C->>C: the browser goes to redirectTo
```

- The stored result holds the code in plain text, so a retry with the same key gets the same
  address while the code is still good. It's the one place a code's plain value is kept, and it's
  kept there on purpose: the code is useless without the agent's PKCE verifier, which never reaches
  lume before the exchange, works once, and dies after a minute.
- The connection's client is the authorization's. The person's other connections, with the same
  client or another, stay: each allowed request is a connection of its own.
