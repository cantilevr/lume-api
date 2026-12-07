# Delete finished imports

## What it does

Deletes an account's imports that finished 30 days ago or more, and every change row about them (see
`patterns/retention.md`). Their files went the day after they finished.

## Who

`cellar:imports:delete`, held only by the `SystemActor`. Sent by `FinishedImportCleanup`, a daily job,
once per open account; skipped quietly for an account with Cellar off.

## The command

`DeleteFinishedImports.Command : Command<Int>, ForAccount`, answering how many it deleted. It calls
`ImportStore.deleteFinished(account)`, which deletes through `ImportRepository.deleteFinishedBefore`
with the clock's now less 30 days, and the change rows about them, in one transaction.

## Refusals

None of its own.
