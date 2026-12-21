# Add a wine

## What it does

The seller adds a wine, as a draft. It may be incomplete: anything left empty is listed in `missing`
until it's filled in. A wine the same as one the account has, its producer, vintage and a name alike,
is refused, naming that wine. Its listing is created in `listing`, in the same transaction, and the wine takes
the listing's id.

## Who

`cellar:wines:add`, held by `OWNER`; open to agents.

## The endpoint

`POST /accounts/{accountId}/cellar/wines`, with `Idempotency-Key`.

| Request field | Type | Rule |
|---|---|---|
| `producer`, `region` | Text, or `null` | Trimmed, up to 120 characters; blank is none |
| `grapes` | List of text | At most 10, each trimmed, 1 to 120 characters; no grape twice, case and accents ignored |
| `vintage` | Number, or `null` | A year from 1800 to this year |
| `alcohol` | Number, or `null` | Tenths of a percent, 0 to 250 |
| `name` | `{pt, en}`, or `null` | Each trimmed, up to 120 characters |
| `notes` | `{pt, en}`, or `null` | Each trimmed, up to 2,000 characters |
| `offers` | List | At most 20, each `volumeMl` above 0, `units` 1 or more, `price` above 0, an optional `label` `{pt, en}` up to 80 characters each, and no `id`, since `NewOfferRequest` has none. No two alike |

It answers 201 with the wine, `WineResponse`, `DRAFT`.

## The tool

`cellar_add_wine`, `AddWineTool` (see `../mcp.md`). The account is the agent's own. It takes
`AddWineRequest` itself, with the rules above, and answers as the endpoint does, its refusals as
tool errors with the same codes and fields. It isn't marked idempotent: a repeat of an add that
landed is refused `cellar.wine.duplicate`, naming the wine, but a wine with no producer or no name is
added again.

## The command

`AddWine.Command : Command<WineView>, ForAccount`.

```mermaid
classDiagram
  class AddWine {
    <<CommandUseCase>>
    +permission WINES_ADD
    +execute(Command) WineView
  }
  class AddWine_Command {
    +AccountId account
    +WineFacts facts
    +NewListing listing
  }
  AddWine ..> AddWine_Command
  AddWine --> WineStore
  AddWine --> FileIntake : publicUrl, for the sheet
  AddWine ..> WineView : WineView.from(record, sheetUrl)
```

`WineForm`, in the web adapter, builds the facts and the listing through `Fields`, `Vintage` with the
clock's year.

A new wine has no sheet, so its `sheetUrl` is `null`; `AddWine` reads it through
`FileIntake.publicUrl` as every use case answering a wine does. The photo's URL is the listing's,
`null` until a photo is added.

## Refusals

| Status | Code | When |
|---|---|---|
| 422 | `request.invalid`, field `version` or `offers[i].id`: `request.field.unknown` | A version, or an offer's id, was sent |
| 422 | `request.invalid`, field `producer` or `region`: `cellar.producer.too_long`, `cellar.region.too_long` | Over 120 characters |
| 422 | `request.invalid`, field `grapes[i]`: `cellar.grape.required`, `cellar.grape.too_long` | Blank, or over 120 characters |
| 422 | `request.invalid`, field `grapes`: `cellar.grapes.duplicate` | The same grape twice |
| 422 | `cellar.grapes.duplicate`, no field | Two grapes the domain tells apart but `cellar.pt_primary` holds equal, such as "Weißburgunder" and "Weissburgunder": the database's unique index refuses them (see `persistence.md`) |
| 422 | `request.invalid`, field `grapes`: `cellar.grapes.too_many`, with `max` 10 | Over 10 |
| 422 | `request.invalid`, field `offers`: `listing.offers.too_many`, with `max` 20 | Over 20 |
| 422 | `request.invalid`, field `offers[i].label.<language>`: `listing.label.too_long` | Over 80 characters |
| 422 | `request.invalid`, field `vintage`: `cellar.vintage.invalid` | Before 1800, or after this year |
| 422 | `request.invalid`, field `alcohol`: `cellar.alcohol.invalid` | Under 0 or over 250 |
| 422 | `request.invalid`, field `name.<language>`, `notes.<language>`: `listing.name.too_long`, `listing.description.too_long` | Too long. `listing` names the description's field `description`; the use case puts it on `notes` |
| 422 | `request.invalid`, field `offers[i].<field>`: `listing.quantity.invalid`, `listing.offer.units_invalid`, `listing.offer.price_invalid` | Volume, units or price out of range |
| 422 | `request.invalid`, field `offers`: `listing.offer.duplicate` | Two offers alike |
| 422 | `request.invalid`, field `name.<language>`, `notes.<language>`, `offers[i].label.<language>`: `language.invalid` | A key that isn't `pt` or `en` |
| 422 | `request.invalid`, field `name.<language>`, `notes.<language>`, `offers[i].label.<language>`: `listing.language.unused` | A text in a language the account doesn't have |
| 422 | `cellar.wine.duplicate`, with `wine` | The account has a wine with the same producer and vintage (or both without one) whose name shares a text with this one's, in any language, case and accents ignored (see `domain.md`, `WineIdentity`). A wine with no producer or no name is never refused for it |

The controller answers every refusal of the form's own values at once. `listing` checks the units,
the prices, the number of offers, offers alike and the languages the account has, inside the
transaction, so its refusals come only once the form's own values pass. The duplicate is checked in
the transaction too, before the listing is written.

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Console
  participant Ctl as WineController
  participant D as Dispatcher
  participant UC as AddWine
  participant St as WineStore
  participant A as AccountApi
  participant LA as ListingApi
  participant Repo as WineRepository
  participant P as EventPublisher
  participant DB as Postgres
  participant FI as FileIntake
  C->>Ctl: POST /accounts/[accountId]/cellar/wines, with Idempotency-Key
  Ctl->>Ctl: WineForm builds the facts and the listing, Fields collecting refusals
  Ctl->>D: send(AddWine.Command)
  D->>D: cellar:wines:add, Cellar on, claim under the account
  D->>UC: execute(command)
  UC->>St: add(account, facts, listing)
  St->>DB: open the transaction, in that account
  St->>A: get(account), for its languages
  St->>St: WineOffers.check(offers)
  St->>DB: TransactionLocks WINE_IDENTITY for the account, held until the transaction ends
  St->>DB: WineRepository.findSame(account, producer, vintage)
  St->>LA: getAll(account, those ids), for their names
  alt one of them is the same wine
    St-->>D: 422 cellar.wine.duplicate, with its id, nothing saved
  end
  St->>LA: create(account, listing, languages)
  LA->>DB: the listing, its offers and texts
  LA-->>St: ListingDetails, with its id
  St->>St: Wine.add(listing id, account, facts, now), a draft
  St->>Repo: insert(wine)
  St->>P: publish(WineAdded), stored in the same transaction
  St->>DB: commit
  St-->>UC: WineRecord
  UC->>FI: publicUrl(sheet), when the wine has one, never for a new wine
  UC->>UC: WineView.from(record, sheetUrl), with missing, from the record's languages
  UC-->>D: the view
  D->>DB: store the result, marked done
  Ctl-->>C: 201
```
