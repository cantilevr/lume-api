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
  WineBuilder ..> ListingApi : create, in the same fixture command
  WineBuilder ..> WineRepository : insert
  WineBuilder ..> ImportRepository : insert
  FakeWineAgent ..|> WineAgent
```

- `aWine()` creates its listing through `ListingApi`, in the same fixture command, as `WineStore`
  does, then the wine. Every argument has a default: `facts` none at all (no producer, region, grapes,
  vintage or alcohol), `name` and `notes` none, `offers` none, `status` `DRAFT`, and `sheet` none.
  `cellar`'s fixtures use `listing`'s `Api`, never its fixtures.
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
- `WineRows` reads and writes the tables under each transaction mark, for the policies' tests.
