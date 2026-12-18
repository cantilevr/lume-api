# Run an import

## What it does

Reads a started import's files through the AI model and saves what it finds as draft wines, then
marks the import done; or, when the files hold too much text, the model fails three times, it finds
no wines, or every wine it finds is already in the catalogue, marks it failed. Either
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
  alt over 200,000 characters of text
    UC->>St: fail(account, import, TOO_MUCH), without asking the model
  end
  loop up to 3 times, outside any transaction, 60 seconds each
    UC->>Ag: read(the import's files)
    Ag->>Ag: FileStore.read each file, then ask the model
  end
  alt R2 doesn't answer
    UC-->>D: Unavailable, the event's delivery retries later
  end
  alt the third try fails
    UC->>St: fail(account, import, UNREADABLE)
  else it answers no wines
    UC->>St: fail(account, import, NO_WINES)
  else it answers drafts
    UC->>St: finish(account, import, drafts)
    St->>WS: addDrafts(account, drafts), in the same transaction, duplicates left out
    loop each draft kept
      WS->>P: publish(WineAdded)
    end
    WS-->>St: the new wines' ids
    alt drafts answered, every one left out as a duplicate
      St->>St: fail ALREADY_LISTED, in the same transaction, no wine saved
    end
  end
  St->>P: publish(ImportFinished), stored in the same transaction
  St->>St: commit
  St-->>UC: the import
  alt finish refused anything, rolled back
    UC->>St: fail(account, import, UNREADABLE), a transaction of its own
  end
```

- `addDrafts` saves each draft as a `DRAFT` wine, with its listing, and publishes a `WineAdded` for each,
  after making it savable as `application.md` says: values that don't pass are left empty, offers
  without a volume or price left out, duplicates and anything over the limits dropped, only the first
  200 drafts kept. A draft the same as a wine the account has, or as a draft kept before it in the
  same import, is dropped too, checked under the account's lock, `LockSpace.WINE_IDENTITY`, as adding a
  wine is (see `application.md`), so an import of a list already in the catalogue adds nothing twice.
  An import whose every draft was dropped so fails as `ALREADY_LISTED`, `cellar.import.already_listed`,
  not `NO_WINES`: the model found wines, and the catalogue has them all.
- `finish` and `fail` lock the import and do nothing when it's no longer `RUNNING`, so a second
  delivery, or the daily job failing a stuck import, can't finish it twice.
- The listener runs on `cellar`'s own executor, `imports`, 2 threads, so a run never holds the
  threads every other event's listener shares (see `application.md`).
- The model is asked outside any transaction, so a slow answer holds no connection. Three tries of 60
  seconds take about 3 minutes, under the 5 minutes after which a delivery still running is taken
  over; a delivery taken over anyway finds the command claimed, and is retried until the import is
  finished.
- Only the model's failures count as tries: a timeout, an error answer, or an answer that isn't the
  JSON asked for. A failure that isn't the model's, such as the database or R2 not answering, fails
  the command, not the import: its claim is released, and the event's next delivery runs it again
  from the start. An import still running after an hour is failed by `DeleteFinishedImports`.
- When `finish` is rolled back, the `fail` after it is still the command's one writing transaction,
  since the rolled-back one marked nothing written.
