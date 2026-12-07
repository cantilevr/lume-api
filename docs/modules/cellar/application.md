# cellar: application

What the use cases call. Each use case's own classes will be in its file under `use-cases/`.

`cellar` has no `Api`: no other module calls it.

## Services, ports, permissions

```mermaid
classDiagram
  class CellarPermissions {
    <<object>>
    WINES_ADD
    WINES_CHANGE
    WINES_REMOVE
    WINES_PUBLISH
    WINES_UNPUBLISH
    WINES_LIST
    WINES_VIEW
    PHOTOS_UPLOAD
    PHOTOS_CHANGE
    PHOTOS_REMOVE
    SHEETS_UPLOAD
    SHEETS_CHANGE
    SHEETS_REMOVE
    FILES_SWEEP
    SELLERS_VIEW
    CATALOGUE_LIST
    CATALOGUE_VIEW
    IMPORTS_UPLOAD
    IMPORTS_START
    IMPORTS_RUN
    IMPORTS_VIEW
    IMPORTS_DELETE
  }
  class WineStore {
    <<Transactional>>
    -Clock clock
    +add(@InAccount account, facts, item) WineRecord
    +change(@InAccount account, id, version, facts, item) WineRecord
    +remove(@InAccount account, id, version)
    +publish(@InAccount account, id, version) WineRecord
    +unpublish(@InAccount account, id, version) WineRecord
    +changePhoto(@InAccount account, id, version, key) WineRecord
    +removePhoto(@InAccount account, id, version) WineRecord
    +changeSheet(@InAccount account, id, version, key) WineRecord
    +removeSheet(@InAccount account, id, version) WineRecord
    +addDrafts(@InAccount account, drafts) List~ItemId~
  }
  class WineReader {
    <<ReadOnly>>
    +get(@InAccount account, id) WineRecord
    +page(@InAccount account, request) Page~WineRecord~
    +publishedPage(@InAccount account, request) Page~WineRecord~
    +published(@InAccount account, id) WineRecord
    +filters(@InAccount account) WineFilters
    +suggest(@InAccount account, field, prefix) List~String~
    +filesInUse(@InAccount account) Set~FileKey~
  }
  class WineRecord {
    +Wine wine
    +CatalogueItem item
  }
  class SellerReader {
    +resolve(address) Seller?
  }
  class Seller {
    +AccountId account
    +AccountSummary details
  }
  class ImportStore {
    <<Transactional>>
    -Clock clock
    +start(@InAccount account, files) Import
    +finish(@InAccount account, id, drafts) Import
    +fail(@InAccount account, id, failure) Import
    +deleteFinished(@InAccount account) Int
  }
  class ImportReader {
    <<ReadOnly>>
    +get(@InAccount account, id) Import
  }
  class WineDraft {
    +String? producer
    +String? region
    +List~String~ grapes
    +Int? vintage
    +Int? alcohol
    +Map~Language,String~ name
    +Map~Language,String~ notes
    +List~DraftOffer~ offers
  }
  class DraftOffer {
    +String? label
    +Int? volumeMl
    +Int? units
    +Long? cents
  }
  class WineAgent {
    <<interface>>
    +read(files) List~WineDraft~
  }
  class WineRepository {
    <<interface>>
    +find(id) Wine?
    +insert(wine)
    +update(wine)
    +delete(id)
  }
  class ImportRepository {
    <<interface>>
    +find(id) Import?
    +insert(import)
    +update(import)
  }
  WineStore --> WineRepository
  WineStore ..> EventPublisher : WineAdded, WineChanged, WinePublished, WineUnpublished, WineRemoved
  WineStore ..> CatalogueApi : create, change, changePhoto, removePhoto, remove
  WineStore ..> WineOffers : check
  WineReader --> WineRepository
  WineReader ..> CatalogueApi : get, getAll
  SellerReader ..> AccountApi : byAddress, get
  SellerReader --> Seller
  ImportStore --> ImportRepository
  ImportStore ..> WineStore : addDrafts, in finish's transaction
  ImportReader --> ImportRepository
  WineAgent ..> WineDraft
  ImportStore ..> EventPublisher : ImportStarted, ImportFinished
```

- **`WineRecord`** pairs a wine with its item, so every view is built from one value.
- **A wine's version guards its item too.** Every change to an item goes through `WineStore`, which
  always updates the wine's row with the version check, in the same transaction as
  `CatalogueApi`'s call. So the client sees one `version`, the wine's, and a change that loses it is
  refused with `conflict.stale`, with nothing saved.
- **Every change to a wine publishes an event,** only when something changed, each with
  `Subject("wine", id)`: `WineAdded` (one per draft an import makes, too), `WineChanged` (its facts,
  item, photo or sheet), `WinePublished`, `WineUnpublished` and `WineRemoved`. No module listens to
  them; they reach the account's streams, so another tab or another owner sees the change.
- **`change`** checks the offers with `WineOffers.check`, applies the facts, and, when the wine is
  published, refuses one that would leave it incomplete. Then it calls `CatalogueApi.change`.
- **`remove`** deletes the wine and its item. Its photo and sheet are left for the sweeps.
- **Photos and sheets** are accepted by the use case with `platform`'s `FileIntake` before the store
  is called: the photo under `catalogue`'s prefix, with `CatalogueApi.photoRules`; the sheet under
  `cellar`'s, with the sheet's rules, PDF up to 10 MB (10485760 bytes).
- **Sweeping unused files:** a daily job, with `cellar:files:sweep` held by the system, like the
  logo sweep. The files in use under `cellar`'s prefix are the wines' sheets and the running imports'
  files, so a finished import's files go the next day.
- **Deleting finished imports:** a daily job, with `cellar:imports:delete` held by the system, deletes
  the imports that finished 30 days ago or more (see `patterns/retention.md`).
- **`suggest(field, prefix)`** answers the producers, regions or grapes the account has typed before
  that start with the prefix, ignoring case and accents, so a seller types each the same way every
  time. `page` sorts by producer, region, vintage and id, case and accents ignored (see
  `persistence.md`).
- **`SellerReader.resolve(address)`** runs outside any account. It asks `AccountApi.byAddress` for the
  account, then `AccountApi.get` for its details, and answers none when no account has the address or
  the account has Cellar off. The public use cases refuse none with 404 `cellar.seller.not_found`,
  then read inside the account it names.
- **`ImportStore.finish(drafts)`** saves the drafts through `WineStore.addDrafts`, in its own
  transaction, so the wines and the finished import are saved together, or not at all. `WineDraft` is
  what the model read for one wine, as raw values: `addDrafts` passes each through its value type and
  leaves empty what doesn't pass, for the seller to fill in. `finish` with no drafts fails the import
  as `NO_WINES`.
- **`WineAgent`** is the port to the AI model that reads a seller's files. Its adapter is in
  `adapter/agent/`. Which model, and its data processing terms, is settled when Import is planned.
- `CellarPermissions` is an `object`, made a bean beside it. The anonymous actor holds
  `SELLERS_VIEW`, `CATALOGUE_LIST` and `CATALOGUE_VIEW`; the system `FILES_SWEEP`, `IMPORTS_RUN` and
  `IMPORTS_DELETE`;
  the rest are role permissions.

## Running an import

```mermaid
sequenceDiagram
  autonumber
  actor Seller
  participant C as Console
  participant API as cellar
  participant L as Listener cellar-run-import
  participant M as AI model
  participant S as Streams, in platform
  Seller->>C: uploads the files, starts the import
  C->>API: POST /accounts/[accountId]/cellar/imports
  API->>API: accept the files, save the import RUNNING and ImportStarted, one transaction
  API-->>C: 202, the import
  API-)L: ImportStarted, after the commit
  L->>API: RunImport, as the system
  API->>M: the files, through WineAgent
  alt the model fails a third time, or finds no wines
    API->>API: the import FAILED, UNREADABLE or NO_WINES, and ImportFinished
  else it answers
    API->>API: the draft wines saved, a WineAdded each, the import DONE, and ImportFinished, one transaction
  end
  API-)S: ImportFinished, after the commit
  S-)C: the event, on the account's stream
  C->>API: GET /accounts/[accountId]/cellar/imports/[importId]
  API-->>C: DONE, with its draft wines
```

- An import is up to 10 files, each a spreadsheet (XLSX or CSV), a PDF or a photo, up to 10 MB.
- `RunImport` retries the model itself, three times, then marks the import failed. It doesn't leave
  it to the event's delivery retries, which stretch to an hour, so the seller is never left waiting.
- `ImportFinished`, like every account event, goes to the account's open streams after the commit
  (see `patterns/live-updates.md`).

## Views

The views several use cases answer with.

```mermaid
classDiagram
  class WineView {
    +ItemId id
    +String? producer
    +TranslatedText? name
    +String? region
    +List~String~ grapes
    +Int? vintage
    +Int? alcohol
    +TranslatedText? notes
    +List~OfferView~ offers
    +String? photoUrl
    +String? sheetUrl
    +WineStatus status
    +List~String~ missing
    +Long version
  }
  class OfferView {
    +OfferId id
    +TranslatedText? label
    +Int volumeMl
    +Int units
    +Money price
  }
  class SellerView {
    +String name
    +String? logoUrl
    +String? whatsapp
    +WineFilters filters
  }
  class WineFilters {
    +List~String~ producers
    +List~String~ regions
    +List~String~ grapes
  }
  class PublicWineView {
    +ItemId id
    +String producer
    +String name
    +String region
    +List~String~ grapes
    +Int? vintage
    +Int alcohol
    +String? notes
    +List~PublicOfferView~ offers
    +String? photoUrl
    +String? sheetUrl
  }
  class PublicOfferView {
    +OfferId id
    +String? label
    +Int volumeMl
    +Int units
    +Money price
  }
  class ImportView {
    +ImportId id
    +ImportStatus status
    +List~ItemId~ wines
    +ImportFailure? failure
  }
  WineView --> OfferView
  SellerView --> WineFilters
  PublicWineView --> PublicOfferView
```

- **`missing`** lists what keeps a draft from being published, so Console shows it before the seller
  tries.
- **The tasting notes are the item's description.**
- **The public views are in one language,** chosen by the request's `Accept-Language`, falling back to
  the account's main language. They hold only published wines.
- **The technical sheet is public, like the photo,** since buyers download it from the shared link.

## Two flows

**Changing a wine:**

```mermaid
sequenceDiagram
  autonumber
  actor Seller
  participant C as Console
  participant W as ChangeWine
  participant S as WineStore
  participant Cat as CatalogueApi
  participant P as EventPublisher
  participant DB as Postgres
  Seller->>C: saves the wine's form
  C->>W: PUT /accounts/[accountId]/cellar/wines/[wineId], version 4
  W->>S: change(account, id, 4, facts, item)
  S->>DB: load the wine
  S->>S: WineOffers.check(offers), wine.changeFacts(facts)
  alt published, and the change leaves it incomplete
    S-->>W: 422 cellar.wine.incomplete, with the fields
  end
  S->>Cat: change(account, id, item)
  Cat->>DB: load the item, apply, update
  S->>DB: update the wine where version = 4, now 5
  alt the version moved on
    S-->>W: 409 conflict.stale, nothing saved
  end
  S->>P: publish(WineChanged), stored in the same transaction
  S->>DB: commit
  S-->>W: WineRecord
  W-->>C: 200, WineView, version 5
```

**A buyer opens a wine on the shared link:**

```mermaid
sequenceDiagram
  autonumber
  actor Buyer
  participant L as lume-cellar
  participant Q as GetSellerWine
  participant SR as SellerReader
  participant A as AccountApi
  participant WR as WineReader
  Buyer->>L: cellar.lumeserve.com/quinta-x/wines/[wineId]
  L->>Q: GET /cellar/sellers/quinta-x/wines/[wineId], as the anonymous actor
  Q->>SR: resolve(quinta-x)
  SR->>A: byAddress(quinta-x), outside any account
  alt no account, or Cellar off
    Q-->>L: 404 cellar.seller.not_found
  end
  Q->>WR: published(account, id), in that account
  alt no such wine, or a draft
    Q-->>L: 404 cellar.wine.not_found
  end
  Q-->>L: 200, PublicWineView in the buyer's language
  L-->>Buyer: the wine's page
```

## Error codes

`CellarErrors` lives in `domain/error/`.

| Constant | Code | Params |
|---|---|---|
| `WINE_NOT_FOUND` | `cellar.wine.not_found` | None |
| `WINE_INCOMPLETE` | `cellar.wine.incomplete` | `missing`: the fields missing |
| `OFFER_NOT_WINE` | `cellar.offer.not_wine` | None |
| `PRODUCER_TOO_LONG` | `cellar.producer.too_long` | `max`: 120 |
| `REGION_TOO_LONG` | `cellar.region.too_long` | `max`: 120 |
| `GRAPE_REQUIRED` | `cellar.grape.required` | None |
| `GRAPE_TOO_LONG` | `cellar.grape.too_long` | `max`: 120 |
| `GRAPES_DUPLICATE` | `cellar.grapes.duplicate` | None |
| `VINTAGE_INVALID` | `cellar.vintage.invalid` | `min`: 1800, `max`: this year |
| `ALCOHOL_INVALID` | `cellar.alcohol.invalid` | `min`: 0, `max`: 250 |
| `SHEET_WRONG_TYPE` | `cellar.sheet.wrong_type` | `allowed`: the types |
| `SHEET_TOO_LARGE` | `cellar.sheet.too_large` | `max`: 10485760, in bytes |
| `SHEET_NOT_UPLOADED` | `cellar.sheet.not_uploaded` | None |
| `SELLER_NOT_FOUND` | `cellar.seller.not_found` | None |
| `IMPORT_NOT_FOUND` | `cellar.import.not_found` | None |
| `IMPORT_FILES_REQUIRED` | `cellar.import.files_required` | None |
| `IMPORT_TOO_MANY_FILES` | `cellar.import.too_many_files` | `max`: 10 |
| `IMPORT_WRONG_TYPE` | `cellar.import.wrong_type` | `allowed`: the types |
| `IMPORT_TOO_LARGE` | `cellar.import.too_large` | `max`: 10485760, in bytes |
| `IMPORT_NOT_UPLOADED` | `cellar.import.not_uploaded` | None |
| `IMPORT_UNREADABLE` | `cellar.import.unreadable` | None: an import's failure, not a refusal |
| `IMPORT_NO_WINES` | `cellar.import.no_wines` | None: an import's failure, not a refusal |
