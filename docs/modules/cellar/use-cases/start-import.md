# Start an import

## What it does

The seller starts an import of the files they uploaded. The API accepts each file, saves the import
as running, and publishes `ImportStarted`; the import then runs on its own (see `run-import.md`),
and Console hears it has finished through the account's stream.

## Who

`cellar:imports:start`, held by `OWNER`.

## The endpoint

`POST /accounts/{accountId}/cellar/imports`, with `Idempotency-Key`.

| Request field | Type | Rule |
|---|---|---|
| `keys` | List of text | 1 to 10 pending keys, each prepared with `imports/upload` |

It answers 202 with `ImportResponse`, `RUNNING`.

## The command

`StartImport.Command : Command<ImportView>, ForAccount`.

```mermaid
classDiagram
  class StartImport {
    <<CommandUseCase>>
    +permission IMPORTS_START
    +execute(Command) ImportView
  }
  class StartImport_Command {
    +AccountId account
    +List~FileKey~ pendingKeys
  }
  StartImport ..> StartImport_Command
  StartImport --> FileIntake : acceptAll, private, under cellar's prefix
  StartImport --> ImportStore
```

## Refusals

| Status | Code | When |
|---|---|---|
| 422 | `request.invalid`, field `keys`: `cellar.import.files_required` | No keys |
| 422 | `request.invalid`, field `keys`: `cellar.import.too_many_files`, with `max` 10 | Over 10 |
| 422 | `request.invalid`, field `keys[i]`: `cellar.import.not_uploaded` | Nothing at the key, a key of another shape or account, or a file replaced while it was checked |
| 422 | `request.invalid`, field `keys[i]`: `cellar.import.wrong_type`, `cellar.import.too_large` | Not really one of the six types, or over 10 MB |
| 409 | `cellar.import.running` | The account has an import running; Console shows it instead |
| 503 | `server.unavailable` | R2 didn't answer. The claim is released, so a retry runs it again |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Console
  participant D as Dispatcher
  participant UC as StartImport
  participant FI as FileIntake
  participant St as ImportStore
  participant P as EventPublisher
  participant DB as Postgres
  C->>D: POST .../cellar/imports, through ImportController
  D->>D: cellar:imports:start, Cellar on, claim under the account
  D->>UC: execute(command)
  UC->>FI: acceptAll(account, cellar, keys, importRules, PRIVATE), outside any transaction
  FI->>FI: each file at once, on its own virtual thread, every refusal collected
  alt any file refused
    UC-->>C: 422, each on keys[i]
  end
  UC->>St: start(account, the final keys)
  St->>DB: insert the import, RUNNING
  alt another import of the account is running
    St-->>C: 409 cellar.import.running, the files left for the sweep
  end
  St->>P: publish(ImportStarted), stored with it
  St->>DB: commit
  UC-->>C: 202, the import
```

Every file is checked before any is saved, and every refusal is reported, each on its `keys[i]`: one
refused refuses the import, and the files already copied are left for the sweep. The files are
private, in the private bucket, under `private/accounts/<id>/cellar/`.
