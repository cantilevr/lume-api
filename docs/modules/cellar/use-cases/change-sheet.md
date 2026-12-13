# Change the technical sheet

## What it does

The seller sets a wine's technical sheet to a PDF they uploaded. As changing the photo (see
`change-photo.md`), but the file is accepted under `cellar`'s prefix with the sheet's rules, and set
on the wine itself, not its listing. The old sheet is left for `cellar`'s daily sweep.

## Who

`cellar:sheets:change`, held by `OWNER`.

## The endpoint

`PUT /accounts/{accountId}/cellar/wines/{wineId}/sheet`, with `Idempotency-Key`, `version` and `key`.
It answers 200 with the wine.

## The command

`ChangeSheet.Command : Command<WineView>, ForAccount`. It calls
`FileIntake.accept(account, cellar, pendingKey, Wine.SHEET_RULES)`, outside any transaction, then
`WineStore.changeSheet`, which locks the wine, sets the key with `wine.changeSheet` and reads its
listing with `ListingApi.get`.

```mermaid
classDiagram
  class ChangeSheet {
    <<CommandUseCase>>
    +permission SHEETS_CHANGE
    +execute(Command) WineView
  }
  class ChangeSheet_Command {
    +AccountId account
    +ListingId wine
    +Long version
    +FileKey pendingKey
  }
  ChangeSheet ..> ChangeSheet_Command
  ChangeSheet --> FileIntake : accept, under cellar's prefix, and publicUrl
  ChangeSheet --> WineStore
  ChangeSheet ..> Wine : SHEET_RULES
  ChangeSheet ..> FileRefusals : the refusal, on key
```

When something changed, it publishes `WineChanged`, which reaches the account's streams.

## Refusals

| Status | Code | When |
|---|---|---|
| 422 | `request.invalid`, field `key`: `cellar.sheet.not_uploaded` | Nothing at the key, a key of another shape or account, or a file replaced while it was checked |
| 422 | `request.invalid`, field `key`: `cellar.sheet.wrong_type` | Not really a PDF |
| 422 | `request.invalid`, field `key`: `cellar.sheet.too_large` | Over 10 MB |
| 409 | `conflict.stale` | The wine changed since that version |
| 404 | `cellar.wine.not_found` | No wine with that id in the account |
| 503 | `server.unavailable` | R2 didn't answer. The claim is released, so a retry runs it again |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Console
  participant D as Dispatcher
  participant UC as ChangeSheet
  participant FI as FileIntake
  participant FS as FileStore
  participant St as WineStore
  participant Repo as WineRepository
  participant LA as ListingApi
  participant P as EventPublisher
  participant DB as Postgres
  C->>D: PUT .../wines/[wineId]/sheet, through WineFileController
  D->>D: cellar:sheets:change, Cellar on, claim under the account
  D->>UC: execute(command)
  UC->>FI: accept(account, cellar, pendingKey, Wine.SHEET_RULES), outside any transaction
  FI->>FS: describe, check, copy to accounts/[id]/cellar/[uuid].pdf
  FI-->>UC: the final key
  UC->>St: changeSheet(account, wine, version, key)
  St->>Repo: lock(account, wine), compare versions
  St->>St: wine.changeSheet(key)
  St->>LA: get(account, wine)
  St->>Repo: update(wine), raising the version
  St->>P: publish(WineChanged), stored in the same transaction
  St->>DB: commit
  UC->>FI: publicUrl(sheet)
  UC-->>C: 200, the wine
```

If the transaction is refused after the copy, the copied file is left for the sweep.
