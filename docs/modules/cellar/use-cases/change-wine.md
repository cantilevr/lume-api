# Change a wine

## What it does

The seller saves the wine's form: its facts, name, tasting notes and offers, all at once. An offer
sent with its `id` keeps it; one without is new; one left out is removed. A published wine stays
published only if the change leaves it complete. A change that makes it the same as another of the
account's wines is refused, naming that wine.

## Who

`cellar:wines:change`, held by `OWNER`; open to agents.

## The endpoint

`PUT /accounts/{accountId}/cellar/wines/{wineId}`, with `Idempotency-Key`.

The same fields as adding a wine (see `add-wine.md`), with `version` required, and each offer's `id`
when it's an offer the wine has. A field left empty clears it. It answers 200 with the wine.

## The tool

`cellar_change_wine`, `ChangeWineTool` (see `../mcp.md`). The account is the agent's own. It takes
`ChangeWineInput`: the wine's `wineId`, and `ChangeWineRequest` under `wine`, with the rules above.
A field the form may leave out, all but `version`, `grapes` and `offers`, is cleared when left out,
as one left empty. It answers as the endpoint does, its refusals as tool errors with the same codes;
every field a refusal names is under `wine.`, such as `wine.producer` or `wine.offers[0].id`, as the
agent sent it.
It's marked idempotent: a repeat of a change that landed carries a stale version, and is refused
`conflict.stale`, changing nothing.

## The command

`ChangeWine.Command : Command<WineView>, ForAccount`.

```mermaid
classDiagram
  class ChangeWine {
    <<CommandUseCase>>
    +permission WINES_CHANGE
    +execute(Command) WineView
  }
  class ChangeWine_Command {
    +AccountId account
    +ListingId wine
    +Long version
    +WineFacts facts
    +ListingInput listing
  }
  ChangeWine ..> ChangeWine_Command
  ChangeWine --> WineStore
  ChangeWine --> FileIntake : publicUrl, for the sheet
  ChangeWine ..> WineView : WineView.from(record, sheetUrl)
```

When something changed, it publishes `WineChanged`, which reaches the account's streams.

## Refusals

Every field refusal of adding a wine, but `version`'s, and:

| Status | Code | When |
|---|---|---|
| 400 | `request.malformed`, field `version`: `request.field.malformed` | No version |
| 400 | `request.malformed`, field `offers[i].id`: `request.field.malformed` | An offer id that isn't a UUID |
| 422 | `request.invalid`, field `offers[i].id`: `listing.offer.not_found` | An offer id the wine doesn't have |
| 422 | `request.invalid`, field `offers[i].id`: `listing.offer.repeated` | An offer id sent a second time |
| 422 | `cellar.wine.incomplete`, with `missing` | The wine is published, and the change would leave it incomplete |
| 422 | `cellar.grapes.duplicate`, no field | Two grapes the domain tells apart but `cellar.pt_primary` holds equal, such as "Weißburgunder" and "Weissburgunder": the database's unique index refuses them (see `persistence.md`) |
| 422 | `cellar.wine.duplicate`, with `wine` | Saved so, the wine would be the same as another of the account's, as adding a wine says; the wine itself is left out of the check |
| 409 | `conflict.stale` | The wine changed since that version; a save of the same wine at the same time waits for the first, then gets this |
| 404 | `cellar.wine.not_found` | No wine with that id in the account |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Console
  participant D as Dispatcher
  participant UC as ChangeWine
  participant St as WineStore
  participant LA as ListingApi
  participant Repo as WineRepository
  participant P as EventPublisher
  participant DB as Postgres
  participant FI as FileIntake
  C->>D: PUT .../cellar/wines/[wineId], version 4, through WineController
  D->>D: cellar:wines:change, Cellar on, claim under the account
  D->>UC: execute(command)
  UC->>St: change(account, wine, 4, facts, listing)
  St->>Repo: lock(account, wine), held until the transaction ends, compare versions
  St->>St: WineOffers.check(offers), wine.changeFacts(facts)
  alt published, and the change leaves it incomplete
    St-->>D: 422 cellar.wine.incomplete, nothing saved
  end
  St->>DB: TransactionLocks WINE_IDENTITY for the account, then findSame(account, producer, vintage, except this wine)
  St->>LA: getAll(account, those ids), for their names
  alt one of them is the same wine
    St-->>D: 422 cellar.wine.duplicate, with its id, nothing saved
  end
  St->>LA: change(account, wine, listing, languages)
  LA->>DB: the listing, its offers and texts, if they changed
  LA-->>St: ListingChange
  opt the facts or the listing changed
    St->>Repo: update(wine), version 4 to 5
    St->>P: publish(WineChanged), stored in the same transaction
  end
  St->>DB: commit
  St-->>UC: WineRecord
  UC->>FI: publicUrl(sheet), when the wine has one
  UC-->>C: 200, the wine, version 5, or 4 if nothing changed
```
