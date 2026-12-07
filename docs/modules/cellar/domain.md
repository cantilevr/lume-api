# cellar: domain

The rules: the wine, the import and their value types. Pure Kotlin.

```mermaid
classDiagram
  class Wine {
    +ItemId item
    +AccountId account
    +Producer? producer
    +Region? region
    +List~Grape~ grapes
    +Vintage? vintage
    +Alcohol? alcohol
    +FileKey? sheet
    +WineStatus status
    +Instant createdAt
    +Long version
    +add(item, account, facts, now)$ Wine
    +changeFacts(facts) Boolean
    +changeSheet(key) Boolean
    +removeSheet() Boolean
    +publish(item) Boolean
    +unpublish() Boolean
    +missing(item) List~String~
  }
  class WineFacts {
    +Producer? producer
    +Region? region
    +List~Grape~ grapes
    +Vintage? vintage
    +Alcohol? alcohol
  }
  class WineItem {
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
  class Import {
    +ImportId id
    +AccountId account
    +List~FileKey~ files
    +ImportStatus status
    +List~ItemId~ wines
    +ImportFailure? failure
    +Instant startedAt
    +Instant? finishedAt
    +Long version
    +start(id, account, files, now)$ Import
    +finish(wines, now)
    +fail(failure, now)
  }
  class ImportFailure {
    <<enum>>
    UNREADABLE
    NO_WINES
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
  class Vintage {
    <<value class>>
    +Int year
    +of(raw, today: Year)$ Vintage
  }
  class Alcohol {
    <<value class>>
    +Int tenths
    +of(raw)$ Alcohol
  }
  Wine --> WineFacts
  Wine --> WineStatus
  Wine ..> WineItem : publish, missing
  WineItem --> WineOffer
  WineOffers ..> WineOffer
  Import --> ImportStatus
  Import --> ImportFailure
  Import ..> Wine : drafts
```

Each change answers whether anything changed, so the service saves only when it did.

- **A wine's id is its item's id**, so one wine has one id in both modules. `cellar` points at the
  item by id, with no foreign key, since they're in different schemas.
- **A wine starts as a draft, and a draft may be incomplete,** so an import can save what it read and
  leave the gaps for the seller.
- **`publish(item)`** refuses with `cellar.wine.incomplete`, with `missing`, the fields missing,
  when any of these is: a producer, a region, at least one grape, the alcohol, a name, at least one
  offer. The vintage may stay empty: Tawny Ports, Rubies and most sparkling wines carry none.
  - The domain can't read `catalogue`'s item, so the service passes a `WineItem`, with only what the
    rule needs, mapped from `CatalogueApi`'s answer.
  - `missing(item)` answers the same list without refusing, so a draft's view can show it.
  - A published wine stays complete: a change that would leave it incomplete is refused the same way.
- **`unpublish`** turns a published wine back into a draft: it leaves the shared link, and keeps
  everything. A seller hides a sold-out wine this way, since stock isn't kept.
- **`WineOffers.check(offers)`:** every offer on a wine has a quantity in millilitres. A bottle of
  750 ml is 1 unit, a case of six is 6 units, a glass is 150 ml. An offer without a quantity, or in
  grams, is refused with `cellar.offer.not_wine`. The service checks it before calling `catalogue`.
- **`Producer` and `Region`** are trimmed, up to 120 characters; blank is none. **`Grape`** is trimmed,
  1 to 120 characters. A wine's grapes are distinct, in the seller's order. All three are free text;
  the suggestions come from what the account has typed before.
- **`Vintage.of(raw, today)`** takes a year from 1800 to `today`, the clock's year, which the service
  passes in, since the domain has no clock. So 2207 typed for 2007 is refused, with
  `cellar.vintage.invalid`.
- **`Alcohol`** is kept in tenths of a percent, from 0 to 250 (0.0% to 25.0%), so 13.5% is `135`.
  Alcohol-free wines are 0.
- **The technical sheet** is a PDF. `changeSheet(key)` sets it, and `removeSheet()` clears it.
- **`Import`** stays in `cellar`, since what it makes is wines. It starts `RUNNING`, and ends either
  `DONE`, with the draft wines it made, or `FAILED`, with why: `UNREADABLE`, the model failed three
  times, or `NO_WINES`, it answered but found none. `finish` with no wines fails it as `NO_WINES`.
