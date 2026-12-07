# Run an import

## What it does

Reads a started import's files through the AI model and saves what it finds as draft wines, then
marks the import done; or, when the model fails three times or finds no wines, marks it failed. Either
way it publishes `ImportFinished`, which reaches the account's streams.

## Who

`cellar:imports:run`, held only by the `SystemActor`. Sent by the listener `cellar:run-import`, on
`ImportStarted`.

## The command

`RunImport.Command : Command<Unit>, ForAccount`, claimed under the account, its id made from the event
and the listener, so an event delivered twice runs it once.

```mermaid
classDiagram
  class RunImport {
    <<CommandUseCase>>
    +permission IMPORTS_RUN
    +execute(Command) Unit
  }
  class RunImport_Command {
    +AccountId account
    +ImportId import
  }
  RunImport ..> RunImport_Command
  RunImport --> ImportReader
  RunImport --> WineAgent
  RunImport --> ImportStore
```

## Refusals

None of its own. An import that's no longer running, already finished by an earlier delivery, is
left as it is.

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant L as Listener cellar-run-import
  participant D as Dispatcher
  participant UC as RunImport
  participant Rd as ImportReader
  participant Ag as WineAgent
  participant St as ImportStore
  participant WS as WineStore
  participant P as EventPublisher
  L->>D: send(RunImport.Command), as the SystemActor
  D->>D: cellar:imports:run, Cellar on (else skipped quietly), claim under the account
  D->>UC: execute(command)
  UC->>Rd: get(account, import)
  alt not RUNNING
    UC-->>D: done, nothing to do
  end
  loop up to 3 times, outside any transaction
    UC->>Ag: read(the import's files)
  end
  alt the third try fails
    UC->>St: fail(account, import, UNREADABLE)
  else it answers no wines
    UC->>St: fail(account, import, NO_WINES)
  else it answers drafts
    UC->>St: finish(account, import, drafts)
    St->>WS: addDrafts(account, drafts), in the same transaction
    loop each draft
      WS->>P: publish(WineAdded)
    end
    WS-->>St: the new wines' ids
  end
  St->>P: publish(ImportFinished), stored in the same transaction
  St->>St: commit
  St-->>UC: the import
```

- `addDrafts` saves each draft as a `DRAFT` wine, with its item, and publishes a `WineAdded` for each. A value the model read that doesn't
  pass its value type, such as an alcohol of 40%, is left empty, for the seller to fill in; an offer
  that doesn't pass is left out.
- The model is asked outside any transaction, so a slow answer holds no connection.
- A failure that isn't the model's, such as the database or R2 not answering, fails the command; the
  event's delivery retries it later.
