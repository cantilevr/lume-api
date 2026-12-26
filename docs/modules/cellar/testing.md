# cellar: test fixtures

```mermaid
classDiagram
  class WineBuilder {
    <<test fixture>>
    +aWine(@InAccount account, facts, name, notes, offers, status, photo, sheet) WineRecord
    +load(@InAccount account, id) Wine?
    +update(@InAccount account, wine) Wine?
    +delete(@InAccount account, id, version) Boolean
    +removeListing(@InAccount account, id)
    +producersAlike(@InAccount account, producer, others) List~Int~
    +grapesAlike(@InAccount account, grapes) Boolean
    +grapes(names) Grapes
    +grapesUnchecked(names) Grapes
    +aText(values) TranslatedText
    +anOffer(volumeMl, units, cents) NewOffer
    +aPublishedWine(@InAccount account, facts, name, notes, offers, sheet) WineRecord
    +anImport(@InAccount account, files, status, wines, failure) Import
  }
  class FakeWineAgent {
    <<test fake>>
    +answers(drafts)
    +failsTimes(n)
    +read(files) List~WineDraft~
  }
  WineBuilder ..> ListingApi : create and changePhoto, in the same fixture command; remove
  WineBuilder ..> WineRepository : insert, update, delete
  WineBuilder ..> ImportRepository : insert
  FakeWineAgent ..|> WineAgent
```

- `aWine()` creates its listing through `ListingApi`, in the same fixture command, as `WineStore`
  does, with the account's languages read through `AccountApi.get`, then the wine. Every argument has
  a default: `facts` none at all (no producer, region, grapes, vintage or alcohol), `name` and `notes`
  none, `offers` none, `status` `DRAFT`, `photo` none, and `sheet` none. A `photo` is a key under
  `listing`'s prefix, set with `ListingApi.changePhoto`; the test puts the file in the fake file store
  when it checks the file itself. A `sheet` is a key under `cellar`'s prefix, written on the wine's
  row. `cellar`'s fixtures use `listing`'s `Api`, never its fixtures.
- `grapes()` makes `Grapes` through the domain; `grapesUnchecked()` makes them past its check, for
  the tests of the database's own. `aText()` makes `listing`'s `TranslatedText`, held to a
  name's limit, `ListingRules.NAME_MAX`, the lowest, so it's valid in any field. `anOffer()` makes a
  `NewOffer`, a 750 ml bottle at 12.50 € by default.
- `aWine()`'s defaults have no producer and no name, so no wine they make is ever refused as a
  duplicate. A test that makes several complete wines in one account gives each its own name, or
  producer, as a seller would; the duplicate check's own tests make the twins on purpose. Run an import's tests answer, through `FakeWineAgent`, drafts
  that are all in the catalogue already, for `ALREADY_LISTED`, and a mix, for the duplicates left out.
- `aPublishedWine()` has every fact: a producer, a region, one grape, 13.5%, a name and a 750 ml offer,
  published. The public endpoints' tests start from it.
- `anImport()` defaults to `RUNNING`, with one file and no wines.
- `FakeWineAgent` replaces the model in every test: it answers one complete draft by default;
  `answers(drafts)` sets what it answers, and `failsTimes(n)` fails the next `n` calls, for the three
  tries and `UNREADABLE`. `OpenRouterWineAgent`'s own test runs against a WireMock server answering as
  OpenRouter does: the request it sends for each kind of file, an answer it reads, one it can't, and a
  timeout.
- `cellar`'s test resources hold four small sample files, an XLSX, a CSV, a PDF and a JPEG, so the
  import's and the sheet's tests put real bytes in the fake file store and `FileType.detect` reads
  them as it would in production.
- `WineRows` reads and writes the tables under each transaction mark, `@EveryAccount` included, for
  the policies' tests. `planOfPage` answers how Postgres runs a page of the wine list, and
  `definitionOf` an index's definition, for the tests of the indexes.
  `changingHeld` raises a wine's version and holds its row until the test releases it, and
  `waitingBehind` counts the transactions waiting on it, for the test of two saves at once.
  `addingHeld` takes `SameWines.lock` for the account and adds a wine through `aWine()`, as
  `WineStore.add` does, then holds its transaction open until the test releases it, for the test of
  two adds of the same wine at once.
  `refusingGrape(grape)` puts a trigger on `cellar.wine_grape`, as the database's owner, raising
  `wine_grape_grape_key`'s violation for that one grape until it's closed, so a write refuses after
  every check passed: the test of a refusal while writing.
- `update()` and `delete()` call `WineRepository.update` and `delete` in a fixture command, for the
  repository's own tests. `update()` also puts an unpublished wine back to published, for the test
  that `LanguagesChanged` delivered twice unpublishes once.
- Each tool's test, `<UseCase>ToolTest`, calls it through `platform`'s MCP test client, as an agent
  connected to the account (see `platform/testing/testing.md`), and check it answers what its
  endpoint does, its refusals as tool errors.
- Add wines' use case test, `AddWinesTest`, sends its command as an `AgentActor` of a real
  connection. It holds one call with a wine refused by its form, one by `listing`, one with grapes
  `cellar.primary` holds equal, one a duplicate of the account's and one of an earlier wine in
  the call, and checks the others are saved, with a `WineAdded` each, and that no refused wine's
  event is published (the streams come later). A refusal while writing is forced with
  `WineRows.refusingGrape`, and fails the whole command with nothing saved.
- `removeListing()` removes a wine's listing alone through `ListingApi.remove`, leaving the wine, so
  removing the wine then fails at its listing: the test that the removal is one transaction.
