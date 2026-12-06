# Sweep unused logos

## What it does

Deletes an account's logo files that no longer belong to it: replaced, removed, or copied by a change
that then failed. Only files other than the current logo, written a day or more ago, are deleted, so a
change in progress is never caught (see `files.md`). A logo replaced or removed is deleted in the next
sweep, however recently it stopped being the logo.

## Who

`account:logos:sweep`, held only by the `SystemActor`. Sent by `UnusedLogoSweep`, a daily job, once
per open account.

## The command

`SweepUnusedLogos.Command : Command<Unit>, ForAccount`, so each account's sweep is claimed. It writes no
rows, so it leaves no change rows in the history.

```mermaid
classDiagram
  class SweepUnusedLogos {
    <<CommandUseCase>>
    +permission LOGOS_SWEEP
    +execute(Command) Unit
  }
  class SweepUnusedLogos_Command {
    +AccountId account
  }
  SweepUnusedLogos ..> SweepUnusedLogos_Command
  SweepUnusedLogos --> AccountReader
  SweepUnusedLogos --> LogoFiles
```

## Refusals

None of its own.

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant J as UnusedLogoSweep
  participant Dir as AccountDirectory
  participant D as Dispatcher
  participant UC as SweepUnusedLogos
  participant Rd as AccountReader
  participant LF as LogoFiles
  participant FS as FileStore
  J->>J: holding its lock, Jobs runs it as the SystemActor
  J->>Dir: openAccounts()
  loop each account
    J->>D: send(SweepUnusedLogos.Command)
    D->>D: check account:logos:sweep, claim under the account
    D->>UC: execute(command)
    UC->>Rd: get(account), for its current logo
    UC->>LF: unused(account, the current logo)
    LF->>FS: list(the account's logo prefix)
    LF-->>UC: the files other than the current logo, a day old or more
    UC->>LF: delete(those keys)
    LF->>FS: delete each
  end
```
