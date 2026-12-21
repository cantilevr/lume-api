# Add wines

## What it does

The seller's agent adds up to 50 wines in one call, each as a draft, as adding a wine does one: a
price list pasted into the agent becomes a catalogue in a few calls, not hundreds. Each wine is checked
on its own: the ones that pass are saved together, and each one refused says why, so one bad row never
sinks the rest. A wine the same as one the account has, or as one earlier in the call, is refused,
naming it, so an agent that retries after a timeout learns the wines are there already.

## Who

`cellar:wines:add`, held by `OWNER`, as adding a wine; open to agents.

## The tool

`cellar_add_wines`, `AddWinesTool` (see `../mcp.md`). There's no endpoint: Console adds one wine at
a time.

| Argument | Type | Rule |
|---|---|---|
| `wines` | List of `AddWineRequest` | 1 to 50, its schema's `minItems` and `maxItems`, each with the fields and rules of adding a wine (see `add-wine.md`) |

It answers `AddWinesResponse`: `results`, one per wine sent, in the order sent, each with its `index`,
and either `wine`, the `WineResponse` added, `DRAFT`, or `problem`, the problem details adding that wine
alone would have answered, its fields named as in `add-wine.md`.

## The command

`AddWines.Command : Command<List<AddWineResult>>, ForAccount`.

```mermaid
classDiagram
  class AddWines {
    <<CommandUseCase>>
    +permission WINES_ADD
    +execute(Command) List~AddWineResult~
  }
  class AddWines_Command {
    +AccountId account
    +List~NewWine~ wines
    +List~RefusedWine~ refused
  }
  class AddWineResult {
    <<sealed>>
    +Int index
  }
  class AddedWine {
    +WineView wine
  }
  class RefusedWine {
    +Refusal refusal
  }
  AddWines ..> AddWines_Command
  AddWines --> WineStore : addAll
  AddWines ..> AddWineResult
  AddWineResult <|-- AddedWine
  AddWineResult <|-- RefusedWine
```

- `AddWinesTool` builds each wine with `WineForm`, as `WineController` does, each through its own
  `Fields`. A wine whose own values don't pass is put in the command's `refused`, as `RefusedWine(index,
  Invalid)`, and never reaches the store; the others are `NewWine`s, each keeping the index it was
  sent at.
- `AddWines` sends the `NewWine`s to `WineStore.addAll`, and answers one result per wine sent, in the
  order sent: the form's refusals and the store's `NotAdded` together, each a `RefusedWine`, and
  `AddedWine` with its `WineView` for each added. A new wine has no sheet, so its `sheetUrl` is
  `null`, without asking `FileIntake`.
- `AddWines` refuses the whole call before calling the store when the wines sent, the `NewWine`s and
  the form's `refused` together, are none or over 50 (`AddWines.MAX`).
- `AddWineResult` is the command's result, stored with it, so a retry with the same command id answers
  the same results (see `patterns/commands.md`). It's stored without a type id, each result told apart
  by its fields (`wine` or `refusal`), and `RefusedWine`'s refusal is written and read as `platform`'s
  `CommandJson.StoredRefusal`, as a stored refusal is; the command's own `refused` is hashed that way
  too. An agent's calls each get their own id, so the store's duplicate check is what makes its
  retries safe.
- `AddWinesTool` maps each `RefusedWine` to its problem with `Problems.of`, as `ProblemHandler`
  would for the refusal alone.

## Refusals

The whole call is refused, nothing saved, when:

| Status | Code | When |
|---|---|---|
| 422 | `request.invalid`, field `wines`: `cellar.wines.required` | No wine |
| 422 | `request.invalid`, field `wines`: `cellar.wines.too_many`, with `max` 50 | Over 50 |
| 400 | `request.malformed`, field `wines[i].<field>`: `request.field.malformed` | A wine can't be read: a field `AddWineRequest` requires is missing, or one is of the wrong type. The arguments are read whole, before the tool runs |
| 422 | `request.invalid`, field `wines[i].<field>`: `request.field.unknown` | A wine has a field `AddWineRequest` doesn't, read as the endpoint reads a body |

Every other refusal is one wine's, in its result, and the others are still added:

| Code | When |
|---|---|
| Every refusal of adding a wine (`add-wine.md`), its field named as there | That wine's values, or its listing's, don't pass |
| `cellar.wine.duplicate`, with `wine` | The account has the same wine |
| `cellar.wine.duplicate`, with `index` | A wine before it in the call is the same, and passed: `index` is its place in the call |
| `cellar.grapes.duplicate`, no field | Two grapes the domain tells apart but `cellar.pt_primary` holds equal, checked before anything is written |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant Ag as The seller's agent
  participant T as AddWinesTool
  participant D as Dispatcher
  participant UC as AddWines
  participant St as WineStore
  participant A as AccountApi
  participant SW as SameWines
  participant LA as ListingApi
  participant Repo as WineRepository
  participant P as EventPublisher
  participant DB as Postgres
  Ag->>T: tools/call cellar_add_wines, 30 wines
  T->>T: WineForm builds each wine, its own Fields, the refused kept with their index
  T->>D: send(AddWines.Command), under a fresh command id
  D->>D: cellar:wines:add, open to agents, Cellar on, claim under the account
  D->>UC: execute(command)
  UC->>St: addAll(account, wines)
  St->>DB: open the transaction, in that account
  St->>A: get(account), for its languages, once
  St->>SW: lock(account), TransactionLocks WINE_IDENTITY, once
  loop each wine, checked, nothing written
    St->>St: WineOffers.check(offers)
    St->>SW: check(account, facts, name), the account's wines
    SW->>DB: findSame, the wines with its producer and vintage
    SW->>LA: getAll(account, those ids), for their names
    St->>SW: checkWithin(account, wine, the wines before it that passed)
    SW->>DB: producersAlike, those with its vintage and a name alike, in cellar.pt_primary
    St->>LA: check(account, listing, languages), refusing as create would
    St->>SW: grapesAlike(account, grapes), in cellar.pt_primary, with two grapes or more
    alt any of these refuses
      St->>St: NotAdded(index, the refusal)
    end
  end
  loop each wine that passed, in the order sent
    St->>LA: create(account, listing, languages)
    St->>Repo: insert(wine), a draft
    St->>P: publish(WineAdded), stored in the same transaction
    St->>St: Added(index, record)
  end
  alt a refusal while writing, a bug
    St-->>D: IllegalStateException, the refusal its cause: the command fails, nothing saved, no answer stored
  end
  St->>DB: commit
  St-->>UC: the outcomes
  UC->>UC: WineView.from(record, null) for each added, with the form's refusals, in the order sent
  UC-->>D: the results
  D->>DB: store the result, marked done
  T-->>Ag: structuredContent, AddWinesResponse
```

- **One command, one log entry, one writing transaction:** the wines added are written together, with
  a `WineAdded` each, so Console's stream sees each one. A failure that isn't a refusal, the database
  not answering, rolls back the whole call, and the agent is told the call failed.
- **Every wine is checked before any is written,** so a refused wine writes nothing, not its listing,
  rows or event: the account's streams are told after the commit, of the wines added only. Each check
  is the one adding that wine alone would run, in the same order, so its refusal is the same.
- **A refusal while writing is a bug:** every rule was checked under the lock, which nothing else in the
  account can get past, so the command fails whole rather than saving part of the wines. It's rethrown
  as an `IllegalStateException`, so the command log leaves the call running rather than storing the
  refusal as its answer.
- **The lock is taken once,** before the first wine, and held to the end, so two calls adding the same
  wines at once wait for each other, and the second is told each is a duplicate.
- **Duplicates within the call** are found among the wines before it that passed, with
  `SameWines.checkWithin`, since none is written yet: the names compared as `WineIdentity` does, the
  producers in `cellar.pt_primary`, as against the account's wines, so a call refuses what two calls
  would. The second of two alike is refused as `cellar.wine.duplicate` with `index`, the first one's
  place in the call, not an id.
