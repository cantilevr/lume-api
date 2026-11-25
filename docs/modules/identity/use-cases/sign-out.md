# Sign out

## What it does

Ends the session the request was made with. The person's other sessions, on other devices, stay.

## Who

`identity:sessions:end`, held by every `PersonActor`.

## The endpoint

`DELETE /identity/sessions/current`. It answers 204, clearing the cookie.

## The command

Outside any account: neither claimed nor logged. It takes the session from the actor.

```mermaid
classDiagram
  class SignOut {
    <<CommandUseCase>>
    +permission SESSIONS_END
    +execute(Command)
  }
  class SignOut_Command {
    +SessionId session
  }
  SignOut ..> SignOut_Command
  SignOut --> SessionStore
```

## Refusals

None of its own. A request with an ended session is refused by the filter, with a 401.

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Client
  participant Ctl as IdentityController
  participant D as Dispatcher
  participant UC as SignOut
  participant St as SessionStore
  participant Repo as SessionRepository
  C->>Ctl: DELETE /identity/sessions/current, with the cookie
  Ctl->>D: send(SignOut.Command), with the actor's session
  D->>D: allows PersonActor identity:sessions:end
  D->>UC: execute(command), not claimed
  UC->>St: signOut(session)
  St->>Repo: session.end(now), then update
  UC-->>D: done
  D-->>Ctl: done
  Ctl-->>C: 204, the cookie cleared
```
