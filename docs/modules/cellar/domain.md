# cellar: domain

The rules: the wine, the import and their value types. Pure Kotlin.

```mermaid
classDiagram
  class Wine {
    +ListingId listing
    +AccountId account
    +WineFacts facts
    +FileKey? sheet
    +WineStatus status
    +Instant createdAt
    +Long version
    +SHEET_RULES FileRules$
    +add(listing, account, facts, now)$ Wine
    +changeFacts(facts, listing) Boolean
    +changeSheet(key) Boolean
    +removeSheet() Boolean
    +publish(listing) Boolean
    +unpublish() Boolean
    +missing(listing) List~String~
  }
  class WineFacts {
    +Producer? producer
    +Region? region
    +Grapes grapes
    +Vintage? vintage
    +Alcohol? alcohol
  }
  class WineListing {
    +Boolean named
    +List~WineOffer~ offers
  }
  class WineOffer {
    +Quantity? quantity
    +Int units
  }
  class WineOffers {
    <<domain service>>
    +check(offers)$
  }
  class WineStatus {
    <<enum>>
    DRAFT
    PUBLISHED
  }
  class ImportId {
    <<value class>>
    +UUID value
    +new(clock)$ ImportId
  }
  class Import {
    +ImportId id
    +AccountId account
    +List~FileKey~ files
    +ImportStatus status
    +List~ListingId~ wines
    +ImportFailure? failure
    +Instant startedAt
    +Instant? finishedAt
    +Long version
    +start(id, account, files, now)$ Import
    +finish(wines, now) Boolean
    +fail(failure, now) Boolean
  }
  class ImportFailure {
    <<enum>>
    UNREADABLE
    NO_WINES
    TOO_MUCH
    ALREADY_LISTED
  }
  class ImportStatus {
    <<enum>>
    RUNNING
    DONE
    FAILED
  }
  class Producer {
    <<value class>>
    +String value
    +of(raw)$ Producer?
  }
  class Region {
    <<value class>>
    +String value
    +of(raw)$ Region?
  }
  class Grape {
    <<value class>>
    +String value
    +of(raw)$ Grape
  }
  class Grapes {
    <<value class>>
    +List~Grape~ values
    +NONE$ Grapes
    +of(values)$ Grapes
  }
  class Vintage {
    <<value class>>
    +Int year
    +of(raw, today: Year)$ Vintage
    +stored(year)$ Vintage
  }
  class Alcohol {
    <<value class>>
    +Int tenths
    +of(raw)$ Alcohol
  }
  class WineIdentity {
    +String producer
    +Int? vintage
    +Set~String~ names
    +of(facts, names)$ WineIdentity?
    +sameAs(other) Boolean
  }
  Wine --> WineFacts
  WineFacts --> Grapes
  Grapes --> Grape
  Wine --> WineStatus
  Wine ..> WineListing : publish, missing
  WineListing --> WineOffer
  WineOffers ..> WineOffer
  Import --> ImportStatus
  Import --> ImportFailure
  Import ..> Wine : drafts
  WineIdentity ..> WineFacts
```

Each change answers whether anything changed, so the service saves only when it did.

- **A wine's id is its listing's id**, so one wine has one id in both modules. `cellar` points at the
  listing by id, with no foreign key, since they're in different schemas.
- **A wine starts as a draft, and a draft may be incomplete,** so an import can save what it read and
  leave the gaps for the seller.
- **`publish(listing)`** refuses with `cellar.wine.incomplete`, with `missing`, the fields missing,
  when any of these is, in this order and spelled so: `producer`, `alcohol`, `name`, `offers`.
  Console translates each. The rest may stay empty on a published wine:
  - the vintage, since Tawny and Ruby Ports and most sparkling wines carry none;
  - the region, since a table wine (`Vinho`) or a blend across regions has none;
  - the grapes, since old-vine field blends and many producers don't list them.

  A wine with no region or grapes shows on the shared link, and under no filter for them.

  The domain can't read the wine's listing, which is `listing`'s, so the service passes a
  `WineListing`, with only what the rule needs: `named`, whether the name has a text in one of the
  account's languages, and the offers; mapped from `ListingApi`'s answer, or from the
  `NewListing` or `ListingInput` being saved.
  - `missing(listing)` answers the same list without refusing, so a draft's view can show it.
  - `changeFacts(facts, listing)` refuses the same way a change that would leave a published wine
    incomplete, the listing being the one about to be saved.
- **`unpublish`** turns a published wine back into a draft: it leaves the shared link, and keeps
  everything. A seller hides a sold-out wine this way, since stock isn't kept.
- **`WineOffers.check(offers)`** guards that every offer on a wine has a quantity in millilitres. A
  bottle of 750 ml is 1 unit, a case of six is 6 units, a glass is 150 ml. Every way in builds a wine's
  offers from `volumeMl`, so a failing check is a bug, not a refusal.
- **Two wines are the same wine** when their producers, their vintages and one of their names match:
  `WineIdentity.of(facts, names)` holds the producer, the vintage and the name's texts, every language's,
  each `folded()`; `sameAs(other)` answers whether the producers are equal, the vintages equal (two
  wines without one are equal), and the names share a text, whatever its language, so "Quinta X
  Reserva" in Portuguese matches the same words in English. A wine with no producer, or no name, has no
  identity (`of` answers none) and is never the same as another, so a draft still being filled in is
  never refused for it. The domain can't read the listing, so the service passes the name's texts, as
  it passes `WineListing`. The service refuses a wine the same as another of the account's with
  `cellar.wine.duplicate` (see `application.md`).
- **`Producer` and `Region`** are trimmed, up to 120 characters; blank is none. **`Grape`** is trimmed,
  1 to 120 characters. **`Grapes`** are a wine's, in the seller's order: `Grapes.of` refuses more
  than 10 with `cellar.grapes.too_many`, then two that are the same with `cellar.grapes.duplicate`,
  one refusal at a time, as `Languages` does. Two are the same when they match trimmed, lowercased and
  without accents, `shared`'s `folded()`. The database's unique index, in
  `cellar.pt_primary`, is the last word: its violation is the same refusal (see `persistence.md`).
  All three are free text; the suggestions come from what the account has typed before.
- **`Vintage.of(raw, today)`** takes a year from 1800 to `today`, the clock's year, which the service
  passes in, since the domain has no clock. So 2207 typed for 2007 is refused, with
  `cellar.vintage.invalid`. `Vintage.stored(year)` rebuilds one read from the database without
  checking it against today: the row's check keeps it from 1800, and a vintage valid when written
  stays so.
- **`Alcohol`** is kept in tenths of a percent, from 0 to 250 (0.0% to 25.0%), so 13.5% is `135`.
  Alcohol-free wines are 0.
- **The technical sheet** is a PDF. `changeSheet(key)` sets it, and `removeSheet()` clears it; each
  answers false when the sheet was already that key, or already none. A new wine has none.
- **`SHEET_RULES`** are the sheet's `FileRules`, `platform`'s: a PDF up to 10 MB (10485760 bytes),
  refused with `cellar.sheet.wrong_type`, `cellar.sheet.too_large` and `cellar.sheet.not_uploaded`.
- **`Import`** stays in `cellar`, since what it makes is wines. `finish` and `fail` answer false, and
  change nothing, when it's no longer running. It starts `RUNNING`, and ends either
  `DONE`, with the draft wines it made, or `FAILED`, with why: `UNREADABLE`, the model failed three
  times, `NO_WINES`, it answered but found none, `TOO_MUCH`, the files held more text than the
  model reads, or `ALREADY_LISTED`, every wine it found is already in the catalogue, or the same as
  another it found. `finish` with no wines fails it as `NO_WINES`; the service fails it as
  `ALREADY_LISTED` when the model answered drafts and every one was left out as a duplicate (see
  `application.md`).
