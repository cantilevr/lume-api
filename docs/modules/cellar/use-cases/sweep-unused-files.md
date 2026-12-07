# Sweep unused files

## What it does

Deletes an account's files under `cellar`'s prefix that no longer belong to anything: sheets replaced
or removed, files copied by a change that then failed, and finished imports' files. Only files written
a day or more ago are deleted.

## Who

`cellar:files:sweep`, held only by the `SystemActor`. Sent by `UnusedCellarFileSweep`, a daily job,
once per open account; skipped quietly for an account with Cellar off.

## The command

`SweepUnusedFiles.Command : Command<Unit>, ForAccount`, so each account's sweep is claimed. It writes
no rows.

```mermaid
classDiagram
  class SweepUnusedFiles {
    <<CommandUseCase>>
    +permission FILES_SWEEP
    +execute(Command) Unit
  }
  SweepUnusedFiles --> WineReader : filesInUse
  SweepUnusedFiles --> FileIntake : unused, delete
```

## Refusals

None of its own.

## The flow

As sweeping unused logos (see `account/use-cases/sweep-unused-logos.md`): `WineReader.filesInUse`
answers the wines' sheets and the running imports' files, and `FileIntake.unused(account, cellar,
those)` the rest a day old or more, which it deletes.
