# Sweep unused files

## What it does

Deletes an account's files under `cellar`'s prefix that no longer belong to anything: sheets replaced
or removed, files copied by a change that then failed, and finished imports' files. Only files written
a day or more ago are deleted.

## Who

`cellar:files:sweep`, held only by the `SystemActor`. Sent by `UnusedCellarFileSweep`, a daily job,
once per open account, Cellar on or off (`AccountDirectory.openAccounts`): a job's command isn't
checked for the product (see `patterns/tenancy.md`), so a seller's private files go even while Cellar
is off.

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
answers the wines' sheets and the running imports' files. `FileIntake.unused(account, cellar, those,
PUBLIC)` and `unused(account, cellar, those, PRIVATE)` answer the rest, under each prefix, a day old
or more, which it deletes. A file left from an import refused at its start is never in use, so it
goes too.

Until Import, files are public only (see `platform/files/files.md`): `filesInUse` answers the wines'
sheets, `WineRepository.sheetKeys(account)`, and `unused(account, cellar, those)` lists the public
prefix alone.
