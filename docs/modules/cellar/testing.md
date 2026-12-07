# cellar: test fixtures

```mermaid
classDiagram
  class WineBuilder {
    <<test fixture>>
    +aWine(@InAccount account, facts, name, notes, offers, status, sheet) WineRecord
    +aPublishedWine(@InAccount account, facts, name, notes, offers, sheet) WineRecord
    +anImport(@InAccount account, files, status, wines, failure) Import
  }
  class FakeWineAgent {
    <<test fake>>
    +answers(drafts)
    +failsTimes(n)
    +read(files) List~WineDraft~
  }
  WineBuilder ..> CatalogueApi : create, in the same fixture command
  WineBuilder ..> WineRepository : insert
  WineBuilder ..> ImportRepository : insert
  FakeWineAgent ..|> WineAgent
```

- `aWine()` creates its item through `CatalogueApi`, in the same fixture command, as `WineStore`
  does, then the wine. Every argument has a default: a draft with no facts, and the item's defaults.
  `cellar`'s fixtures use `catalogue`'s `Api`, never its fixtures.
- `aPublishedWine()` is complete: a producer, a region, one grape, 13.5%, a name and a 750 ml offer,
  published. The public endpoints' tests start from it.
- `anImport()` defaults to `RUNNING`, with one file and no wines.
- `FakeWineAgent` replaces the model in every test: it answers one complete draft by default;
  `answers(drafts)` sets what it answers, and `failsTimes(n)` fails the next `n` calls, for the three
  tries and `UNREADABLE`. The real adapter's own test comes with the model's choice.
- `cellar`'s test resources hold four small sample files, an XLSX, a CSV, a PDF and a JPEG, so the
  import's and the sheet's tests put real bytes in the fake file store and `FileType.detect` reads
  them as it would in production.
- `WineRows` reads and writes the tables under each transaction mark, for the policies' tests.
