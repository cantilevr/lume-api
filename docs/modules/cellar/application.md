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
    WINES_UNPUBLISH_UNNAMED
    WINES_LIST
    WINES_VIEW
    PHOTOS_UPLOAD
    PHOTOS_CHANGE
    PHOTOS_REMOVE
    SHEETS_UPLOAD
    SHEETS_CHANGE
    SHEETS_REMOVE
    FILES_SWEEP
    SELLERS_LIST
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
    +add(@InAccount account, facts, listing) WineRecord
    +change(@InAccount account, id, version, facts, listing) WineRecord
    +remove(@InAccount account, id, version)
    +publish(@InAccount account, id, version) WineRecord
    +unpublish(@InAccount account, id, version) WineRecord
    +changePhoto(@InAccount account, id, version, key) WineRecord
    +removePhoto(@InAccount account, id, version) WineRecord
    +changeSheet(@InAccount account, id, version, key) WineRecord
    +removeSheet(@InAccount account, id, version) WineRecord
    +addAll(@InAccount account, wines) List~AddOutcome~
    +addDrafts(@InAccount account, drafts) List~ListingId~
    +unpublishUnnamed(@InAccount account, removed) Int
  }
  class NewWine {
    +Int index
    +WineFacts facts
    +NewListing listing
  }
  class AddOutcome {
    <<sealed>>
    +Int index
  }
  class Added {
    +WineRecord record
  }
  class NotAdded {
    +Refusal refusal
  }
  class SameWines {
    <<component>>
    +lock(account)
    +check(account, facts, name, except)
    +checkWithin(account, wine, before)
    +grapesAlike(account, grapes) Boolean
  }
  class UnpublishUnnamedListener {
    <<Component, adapter/event>>
    +NAME = "cellar:unpublish-unnamed"
    +on(LanguagesChanged)
  }
  class FileRefusals {
    <<object>>
    +onField(field, intake) T
  }
  class WineReader {
    <<ReadOnly>>
    +get(@InAccount account, id) WineRecord
    +page(@InAccount account, request, query) Page~WineRecord~
    +published(@InAccount account, id) WineRecord
    +filters(@InAccount account) WineFilters
    +suggest(@InAccount account, field, prefix) List~String~
    +countNamedOnlyIn(@InAccount account, language) Long
    +filesInUse(@InAccount account) Set~FileKey~
    +withPublished(accounts) Set~AccountId~ @EveryAccount
  }
  class WineQuery {
    +WineStatus? status
    +String? producer
    +String? region
    +String? grape
    +Set~ListingId~? ids
  }
  class SuggestionField {
    <<enumeration>>
    PRODUCER
    REGION
    GRAPE
    +String key
    +of(key) SuggestionField?
  }
  class WineRecord {
    +Wine wine
    +ListingDetails listing
    +Languages languages
  }
  class SellerReader {
    +resolve(address String) Seller?
  }
  class Seller {
    +AccountId account
    +AccountSummary details
    +languageFor(accepted) Language
  }
  class ImportStore {
    <<Transactional>>
    -Clock clock
    +start(@InAccount account, files) Import
    +finish(@InAccount account, id, drafts) Import
    +fail(@InAccount account, id, failure) Import
    +cleanUp(@InAccount account) Int
  }
  class ImportReader {
    <<ReadOnly>>
    +get(@InAccount account, id) ImportRecord
  }
  class ImportRecord {
    +Import import
    +List~WineRecord~ wines
  }
  class WineDraft {
    +String? producer
    +String? region
    +List~String~ grapes
    +Int? vintage
    +Int? alcohol
    +String? name
    +String? notes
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
    +find(account, id) Wine?
    +findAll(account, ids) List~Wine~
    +lock(account, id) Wine?
    +page(account, request, query) Page~Wine~
    +count(account, query) Long
    +countPublished(account, ids) Long
    +insert(wine)
    +update(wine) Wine?
    +delete(account, id, version) Boolean
    +suggest(account, field, prefix) List~String~
    +filters(account) WineFilters
    +sheetKeys(account) Set~FileKey~
  }
  class SellerRepository {
    <<interface>>
    +withPublished(accounts) Set~AccountId~
  }
  class ImportRepository {
    <<interface>>
    +find(account, id) Import?
    +lock(account, id) Import?
    +insert(import)
    +update(import) Boolean
    +runningFileKeys(account) Set~FileKey~
    +deleteFinishedBefore(account, cutoff) Int
    +runningSince(account, cutoff) List~Import~
  }
  WineStore --> WineRepository
  WineStore ..> EventPublisher : WineAdded, WineChanged, WinePublished, WineUnpublished, WineRemoved
  WineStore ..> ListingApi : create, change, changePhoto, removePhoto, remove, nameOnlyIn
  WineStore ..> WineOffers : check
  WineStore ..> AccountApi : get, for the account's languages
  WineStore --> SameWines : lock, check, checkWithin, grapesAlike
  WineStore ..> AddOutcome : addAll
  AddOutcome <|-- Added
  AddOutcome <|-- NotAdded
  SameWines --> WineRepository : findSame, producersAlike, grapesAlike
  SameWines ..> TransactionLocks : lock(WINE_IDENTITY, account)
  WineStore ..> ListingApi : check, every wine of addAll before any is written
  SameWines ..> ListingApi : getAll, the candidates' names
  SameWines ..> WineIdentity
  UnpublishUnnamedListener ..> Dispatcher : UnpublishUnnamed, on LanguagesChanged
  FileRefusals ..> InvalidValue : put on a field
  WineReader --> WineRepository
  WineReader --> ImportRepository : runningFileKeys
  WineReader --> SellerRepository : withPublished
  WineReader ..> ListingApi : get, getAll, nameOnlyIn
  WineReader ..> AccountApi : get, for the account's languages
  SellerReader ..> AccountApi : byAddress, get
  SellerReader --> Seller
  ImportStore --> ImportRepository
  ImportStore ..> WineStore : addDrafts, in finish's transaction
  ImportReader --> ImportRepository
  ImportReader --> WineRepository : findAll
  ImportReader ..> ListingApi : getAll
  WineAgent ..> WineDraft
  ImportStore ..> EventPublisher : ImportStarted, ImportFinished
```

- **`WineRecord`** pairs a wine with its listing and the account's languages, read in the same
  transaction, so every view is built from one value, `missing` included: a name counts only in one
  of the account's languages. `WineListings.of` builds the `WineListing` the domain reads from
  `ListingDetails` or `NewListing`, with the languages.
- **A wine's version guards its listing too.** Every change to a listing goes through `WineStore`, which
  first loads the wine with `lock`, holding its row until the transaction ends, and refuses another
  version with `conflict.stale`. A second save of the same wine waits for the first, then finds the
  version moved on. So the client sees one `version`, the wine's, and `listing`'s own version check
  can't lose.
- **Only a change that changes something is written.** `ListingApi` answers a `ListingChange`, and the
  wine's own change answers whether its facts changed. When either did, the store writes the wine's
  row, raising its version, and publishes its event; when neither did, it writes nothing and publishes
  nothing, but a stale version is still refused.
- **Every change to a wine publishes an event,** each with `Subject(Module.CELLAR, "wine", id)`:
  `WineAdded` (one per draft an import makes, too), `WineChanged` (its facts, listing, photo or sheet),
  `WinePublished`, `WineUnpublished` and `WineRemoved`. No module listens to them; they reach the
  account's streams, so another tab or another owner sees the change. The streams and `subject`
  come with Cellar's Import milestone; before it, the events carry no `subject`.
- **A wine the same as another of the account's is refused,** with `cellar.wine.duplicate`, params
  `wine`, the other wine's id, so whoever adds it, the seller in Console or their agent retrying a call,
  is told it's there already and where (see `domain.md`, `WineIdentity`). `add`, `change`, `addAll` and
  `addDrafts` check it, inside their transaction, once the wine's own facts pass, before its listing
  is written, through `SameWines`, which holds no transaction of its own and runs in theirs:
  - `SameWines.lock(account)` takes `platform`'s `TransactionLocks.lock(LockSpace.WINE_IDENTITY,
    account)`, held until the transaction ends, so two adds of the same wine at once wait for each
    other and the second finds the first, and other accounts never wait. It's taken once per
    transaction, before the first check.
  - `SameWines.check(account, facts, name, except)` answers nothing for a wine without an identity,
    `WineIdentity.of(facts, name's texts)`. Else it reads the candidates with
    `WineRepository.findSame(account, producer, vintage, except)`, the account's wines with the same
    producer and vintage, in `cellar.pt_primary`, but `except`, the wine being changed; reads their
    names with `ListingApi.getAll`; and refuses with the first, in the list's order, whose identity is
    `sameAs` this one's. `findSame` reads only ids, so a candidate's identity is this wine's facts with
    the candidate's names: its producer and vintage are taken as `findSame` matched them, in
    `cellar.pt_primary`, and so only the names are compared. Two producers that collation holds equal
    but `folded()` doesn't, one spelled with "ß" and the other with "ss", are the same producer, as
    the database sees them.
  - `SameWines.checkWithin(account, wine, before)` is the same check against `before`, the wines
    earlier in an Add wines call that passed, none of them written yet. It answers nothing for a wine
    without an identity. Else it keeps the earlier wines with a producer, the same vintage and a name
    `sameAs` this one's, taking each with this wine's facts and its own names, as `check` does; asks
    `WineRepository.producersAlike` which of their producers equal this one's in `cellar.pt_primary`,
    so "ß" and "ss" are the same producer here too; and refuses with the first, in the call's order,
    as `cellar.wine.duplicate` with `index`, its place in the call. With no earlier wine so named,
    it asks nothing.
  - `change` checks the wine as it would be saved, its own id excepted, so a change that keeps the
    wine as it was passes, and one that makes it another wine's twin is refused.
  - `patterns/modules.md` names `findSame` as the write path's one lookup by criteria (see
    `persistence.md`).
- **`addAll(account, wines)`** adds up to 50 wines for Add wines, in one transaction, the command's
  one writing transaction, in two steps, so a wine refused never writes anything, not even an event:
  1. **It checks every wine first,** writing nothing: it reads the account's languages once, takes
     the lock once, then for each wine runs every rule adding it alone would, in the same order:
     `WineOffers.check`; the duplicate check, against the account's wines with `SameWines.check`,
     and against the wines before it in the call that passed, with `SameWines.checkWithin`, refused
     as `cellar.wine.duplicate` with `index`, the earlier wine's place in the call, since it has no
     id yet; `listing`'s rules through `ListingApi.check(account, listing, languages)`, which refuses
     as `create` would and writes nothing; and the grapes the domain tells apart but
     `cellar.pt_primary` holds equal, through `SameWines.grapesAlike`, which asks the database only
     for two grapes or more, refused as `cellar.grapes.duplicate`, no field, as the unique index
     would on `insert`. A wine refused
     answers `NotAdded(index, refusal)`, `index` the `NewWine`'s, its place in the call.
  2. **Then it writes the wines that passed,** in one go, in the order sent, as `add` does: each
     listing through `ListingApi.create`, each wine through `insert`, a `WineAdded` each, and answers
     `Added(index, record)` for each. Every rule was checked in step 1 under the lock, so a refusal
     here is a bug: it's rethrown as an `IllegalStateException`, the refusal its cause, so the whole
     command fails, nothing saved, and the command log doesn't store it as the call's answer.

  So the wines added are saved together, each refusal is the same as adding that wine alone would
  give, and no refused wine's event reaches the account's streams, which are told after the commit
  (see `patterns/live-updates.md`). A failure that isn't a `Refusal` rolls the whole call back.
- **`change`** applies the facts with `wine.changeFacts(facts, listing)`, the `WineListing` built from the
  incoming `ListingInput`, so a published wine the change would leave incomplete is refused before
  anything is written. Then it calls `ListingApi.change`.
- **`ListingApi`'s refusals** name its input's fields; the use case puts them on the request's own,
  `description` becoming `notes`.
- **`WineOffers.check`** is a guard, not a refusal: a wine's offers are always built in millilitres,
  from `volumeMl`, so an offer without one is a bug, failing loudly.
- **`remove`** deletes the wine where its version matches, then its listing. Its photo and sheet are left
  for the sweeps.
- **Photos and sheets** are accepted by the use case with `platform`'s `FileIntake` before the store
  is called, `FileRefusals.onField` putting its refusal on the request's field (`contentType` or
  `size` when preparing, `key` when changing): the photo public under `listing`'s prefix, with
  `ListingApi.photoRules`; the sheet public under `cellar`'s, with the domain's `Wine.SHEET_RULES`, PDF
  up to 10 MB (10485760 bytes), with `cellar.sheet.wrong_type`, `too_large` and `not_uploaded`.
- **`changeSheet` and `removeSheet`** lock the wine and apply `wine.changeSheet` or `removeSheet`; only
  when it changed is the row written, raising its version, and `WineChanged` published. They read the
  wine's listing with `ListingApi.get`, for the record.
- **The sheet's URL** is the use case's to make: every use case answering a `WineView` passes
  `FileIntake.publicUrl` of the wine's sheet, or `null` without one, to `WineView.from(record,
  sheetUrl)`. The photo's URL is the listing's own.
- **Import files are private,** in the private bucket, under `private/accounts/<id>/cellar/`,
  uploaded there from the start: a seller's price list is theirs. The import's rules are XLSX, CSV, PDF, PNG, JPEG or WebP, up to 10 MB, with
  `cellar.import.wrong_type`, `too_large` and `not_uploaded`.
- **Sweeping unused files:** a daily job, with `cellar:files:sweep` held by the system. The files in
  use are the wines' sheets, under the public prefix, and the running imports' files, under the
  private one, so a finished import's files go at the next sweep.
- **Deleting finished imports:** a daily job, with `cellar:imports:delete` held by the system.
  `ImportStore.cleanUp`, the command's one writing transaction, deletes the imports that finished 30
  days ago or more (see `patterns/retention.md`), and fails the ones still running an hour after they
  started.
- **Both jobs go through every open account,** Cellar on or off, like `listing`'s photo sweep: a
  seller's private files and stuck imports are cleaned up whatever the product's state (see
  `jobs.md`).
- **`suggest(account, field, prefix)`** answers the producers, regions or grapes the account has
  typed before that start with the prefix, ignoring case and accents, so a seller types each the
  same way every time. `SuggestionField` names which one; its `key` is how the query string writes
  it, `producer`, `region` or `grape`, as `Language`'s `key` is.
- **`page`** sorts by producer, region, vintage and id, case and accents ignored, empty values last
  (see `persistence.md`). `WineQuery` holds the list's filters, and the ids a cart asks for, 50 at
  most, which combine with the filters like any other. With ids, the page ignores the cursor and
  the limit and answers every one of those wines, in the list's order, with no next page.
- **`WineStore` passes the account's languages to `ListingApi`,** read with `AccountApi.get` in the
  same transaction, so a wine's texts are only in the account's languages (see `listing`'s
  `domain.md`). It builds `WineListing` with them too: a wine is `named` when its name has a text in
  one of the account's languages, so a name only in a removed language doesn't count.
- **`unpublishUnnamed(account, removed)`** takes back to drafts the published wines whose name was
  only in the languages removed, found with `ListingApi.nameOnlyIn`, publishing a `WineUnpublished`
  for each (see `use-cases/unpublish-unnamed.md`). It locks each wine and writes only the published
  ones. The listener `cellar:unpublish-unnamed`, `UnpublishUnnamedListener` in `adapter/event/`, sends
  it on `account`'s `LanguagesChanged`, when it names a language removed.
- **`WineReader.countNamedOnlyIn(account, language)`** answers how many wines `unpublishUnnamed`
  would take back to drafts if that language were removed, in one read-only transaction: the ids from
  `ListingApi.nameOnlyIn(account, [language])`, then `WineRepository.countPublished(account, ids)`.
  Its own repository method, not `count(account, WineQuery)`, since `WineQuery`'s ids are a cart's, 50
  at most, and a removal may name any number of wines (see `use-cases/count-named-only-in.md`).
- **`SellerReader.resolve(address)`** holds no transaction of its own: it calls `AccountApi.byAddress`,
  outside any account, with the address as typed in the link, then `AccountApi.get`, each in its own.
  It answers none when no account has the address or the account has Cellar off. The public use cases
  refuse none with 404 `cellar.seller.not_found`, then read inside the account it names.
  `Seller.languageFor(accepted)` picks the language they answer in, as the views below say.
- **`ImportReader.get`** answers the import with its wines, whole, in one read-only transaction: the
  wines whose ids it holds, through `WineRepository.findAll`, and their listings through
  `ListingApi.getAll`, in the wine list's order. A wine removed since isn't there. The import keeps
  the ids; the wines know nothing of imports. An import makes 200 wines at most, so they come unpaged.
- **`WineReader.withPublished(accounts)`** answers which of the given accounts have at least one
  published wine, in one query over `cellar.wine` `@EveryAccount`, through
  `SellerRepository.withPublished`, the one read in `cellar` that doesn't take the account, in a
  port of its own so that exception stands apart. `cellar.wine`'s policy lets such a transaction see
  published wines only (see `persistence.md`). Only List the sellers reads across accounts this way.
- **`WineAgent`** is the port to the AI model that reads a seller's files; see below.
- `CellarPermissions` is an `object`, made a bean beside it. The anonymous actor holds
  `SELLERS_LIST`, `SELLERS_VIEW`, `CATALOGUE_LIST` and `CATALOGUE_VIEW`; the system `FILES_SWEEP`, `IMPORTS_RUN`,
  `IMPORTS_DELETE` and `WINES_UNPUBLISH_UNNAMED`; the rest are role permissions. Its `agents`, the
  permissions open to agents (see `platform/security/actors.md`), are `WINES_LIST`, `WINES_VIEW`,
  `WINES_ADD`, `WINES_CHANGE`, `WINES_REMOVE`, `WINES_PUBLISH` and `WINES_UNPUBLISH`: an agent keeps
  the catalogue, never its photos, sheets or imports, and never runs what only the system does.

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
  alt too much text, the model fails a third time, finds no wines, or its drafts are refused
    API->>API: the import FAILED, TOO_MUCH, UNREADABLE, NO_WINES or ALREADY_LISTED, and ImportFinished
  else it answers
    API->>API: the draft wines saved, a WineAdded each, the import DONE, and ImportFinished, one transaction
  end
  API-)S: ImportFinished, after the commit
  S-)C: the event, on the account's stream
  C->>API: GET /accounts/[accountId]/cellar/imports/[importId]
  API-->>C: DONE, with its draft wines
```

- An import is up to 10 files, each a spreadsheet (XLSX or CSV), a PDF or a photo, up to 10 MB.
- **An account runs one import at a time.** Starting one while another is running is refused with
  409 `cellar.import.running`; a partial unique index on the running imports is the last word (see
  `persistence.md`). Console shows the running one instead.
- **The listener `cellar:run-import` runs on its own executor,** `CellarConfig`'s `imports`, 2
  threads, not the 4 every other event's listener shares, since a run waits minutes on the model. A
  pod runs two imports at once; more wait their turn.
- **`RunImport` asks the model itself, up to three times,** each call timing out after
  `lume.agent.timeout`, 60 seconds, with no wait between tries, so a run takes about 3 minutes at
  most, under the 5 minutes after which a delivery still running is taken over. Should one be taken
  over anyway, as when it waited its turn, the second delivery finds the command claimed and is
  retried later (`command.in_progress`), then finds the import finished and leaves it. Only the
  model's own failures count as tries: a timeout, an error answer, or an answer that isn't the JSON
  asked for. After the third, the import fails as `UNREADABLE`.
- **A failure that isn't the model's fails the command,** not the import: R2 not answering while the
  files are read is `Unavailable`, which releases the command's claim, so the event's next delivery
  runs `RunImport` again from the start. An import still running an hour after it started is failed
  by `DeleteFinishedImports`.
- **The text sent is 200,000 characters at most,** every file's together, since a free model reads
  little more. A photo counts as none, since it's sent as an image. Over that, the import fails as
  `TOO_MUCH`, `cellar.import.too_much` with `max` 200000, without asking the model, so the seller
  splits the list into smaller imports.
- **`ImportStore.finish(drafts)`** loads the import with `lock` and does nothing if it's no longer
  running, so a second delivery can't finish it twice. It saves the drafts through
  `WineStore.addDrafts` in the same transaction, so the wines and the finished import are saved
  together, or not at all. With no drafts it fails the import as `NO_WINES`. With drafts, every one of
  them left out by `addDrafts` as a duplicate, it fails it as `ALREADY_LISTED`, so the seller is told
  the wines are in the catalogue already, not that none was found.
- **`addDrafts` makes every draft savable,** since a draft is only what the model read:
  - each value goes through its value type, and one that doesn't pass is left empty, for the seller;
  - the grapes keep their first of each, case and accents ignored, and the first 10;
  - an offer with no `volumeMl` or `cents`, or with a value that doesn't pass, is left out; `units`
    left empty is 1; offers alike keep the first, and the first 20;
  - `name` and `notes` are written in the account's main language, and a `label` too: the seller
    translates them, when the account has two;
  - `alcohol` is in tenths of a percent, as the domain keeps it;
  - only the first 200 drafts are kept;
  - a draft the same as a wine of the account's, or as a draft kept before it, is left out, checked as
    `SameWines.check` does: an import read twice, or a list already typed in, adds nothing twice. As
    for adding a wine, a draft with no producer or no name is never left out for it, and names match
    when they share a text in any language.

  Anything still refused inside `finish` rolls it back, and `RunImport` fails the import as
  `UNREADABLE` in a transaction of its own, so an import never stays running. That is still the
  command's one writing transaction: the one rolled back marked nothing written, since the mark is
  made inside it (see `patterns/commands.md`).
- `ImportFinished`, like every account event, goes to the account's open streams after the commit
  (see `patterns/live-updates.md`).

## The model

- **`OpenRouterWineAgent`**, in `adapter/agent/`, implements `WineAgent` through OpenRouter's
  OpenAI-compatible chat completions API, at `lume.agent.base-url`, with `lume.agent.api-key`, and the
  model `lume.agent.model`, a free vision model for now, such as NVIDIA's Nemotron Nano VL. Changing
  the model is one setting in `lume-infra`.
- It reads each file with `FileStore.read`, then sends:
  - a spreadsheet as text, read with Apache POI, and a CSV as it is;
  - a PDF as its text, read with PDFBox;
  - a photo as an image.
- It counts the text before sending it: over 200,000 characters, every file's together, it throws
  `TooMuchText` without calling the model, and `RunImport` fails the import as `TOO_MUCH`. A free
  model's context holds about that; the setting `lume.agent.max-characters` changes it with the model.
- It asks for JSON in `WineDraft`'s shape, and reads the answer as such; an answer that doesn't read
  is a failure of the model's.
- Each call goes through `OutsideCalls`, service `openrouter`, operation `chat`. Its timeout is
  `lume.agent.timeout`.
- Free models' terms may let the provider log or train on what's sent. That's recorded in
  `lume-backlog`'s Legal and compliance document, as the choice for the testing period.

## Views

The views several use cases answer with.

```mermaid
classDiagram
  class WineView {
    +ListingId id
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
    +Languages languages
    +WineFilters filters
  }
  class WineFilters {
    +List~String~ producers
    +List~String~ regions
    +List~String~ grapes
  }
  class PublicWineView {
    +ListingId id
    +String producer
    +String name
    +String? region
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
  class InLanguage~T~ {
    +Language language
    +T value
  }
  class ImportView {
    +ImportId id
    +ImportStatus status
    +Instant startedAt
    +List~WineView~ wines
    +ImportFailure? failure
  }
  WineView --> OfferView
  SellerView --> WineFilters
  PublicWineView --> PublicOfferView
  InLanguage~T~ ..> PublicWineView
```

- **`missing`** lists what keeps a draft from being published, so Console shows it before the seller
  tries.
- **The tasting notes are the listing's description.**
- **The public views are in one language,** chosen by the request's `Accept-Language`: its languages in
  order of `q`, each matched by its primary tag (`pt-PT` is `pt`), the first that is one of the
  account's, otherwise the account's main one. So a seller with one language answers in it whatever
  is asked. Each text is `TranslatedText.shownIn(language, languages)`: it falls back to the account's
  other language, and a text in a language the account removed never shows. They hold only published
  wines, whose name is always in one of the account's languages: publishing needs it, and removing a
  language unpublishes the wines it leaves unnamed (see `use-cases/unpublish-unnamed.md`). Two
  exceptions show their name in whatever language it has: a wine left so while Cellar was off, and
  one whose publish or change raced the removal.
- **A public use case answers `InLanguage`,** its view with the language chosen, so the controller
  says it in `Content-Language` even when a page holds no wine: listing answers
  `InLanguage<Page<PublicWineView>>`, getting one wine `InLanguage<PublicWineView>`.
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
  participant LA as ListingApi
  participant P as EventPublisher
  participant DB as Postgres
  Seller->>C: saves the wine's form
  C->>W: PUT /accounts/[accountId]/cellar/wines/[wineId], version 4
  W->>S: change(account, id, 4, facts, listing)
  S->>DB: lock the wine, held until the transaction ends
  alt the version moved on
    S-->>W: 409 conflict.stale, nothing saved
  end
  S->>S: WineOffers.check(offers), wine.changeFacts(facts, listing)
  alt published, and the change leaves it incomplete
    S-->>W: 422 cellar.wine.incomplete, with the fields
  end
  S->>DB: TransactionLocks WINE_IDENTITY for the account, then the wines with the same producer and vintage
  alt one of them shares a name
    S-->>W: 422 cellar.wine.duplicate, with the other wine's id
  end
  S->>LA: change(account, id, listing, languages)
  LA->>DB: the listing, its offers and texts, if they changed
  LA-->>S: ListingChange
  opt the facts or the listing changed
    S->>DB: update the wine, version 4 to 5
    S->>P: publish(WineChanged), stored in the same transaction
  end
  S->>DB: commit
  S-->>W: WineRecord
  W-->>C: 200, WineView, version 5, or 4 if nothing changed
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
  Buyer->>L: cellar.lumeserve.com/quinta-x/[wineId]
  L->>Q: GET /cellar/sellers/quinta-x/wines/[wineId], as the anonymous actor
  Q->>SR: resolve(quinta-x)
  SR->>A: byAddress(quinta-x), outside any account, then get(account)
  alt no account, or Cellar off
    Q-->>L: 404 cellar.seller.not_found
  end
  Q->>Q: Seller.languageFor(accepted): the first of the account's languages Accept-Language accepts, else the main one
  Q->>WR: published(account, id), in that account
  alt no such wine, or a draft
    Q-->>L: 404 cellar.wine.not_found
  end
  Q-->>L: 200, PublicWineView in that language, Content-Language, Vary: Accept-Language
  L-->>Buyer: the wine's page
```

## Error codes

`CellarErrors` lives in `domain/error/`.

| Constant | Code | Params |
|---|---|---|
| `WINE_NOT_FOUND` | `cellar.wine.not_found` | None |
| `WINE_INCOMPLETE` | `cellar.wine.incomplete` | `missing`: the fields missing |
| `WINE_DUPLICATE` | `cellar.wine.duplicate` | `wine`: the id of the wine it's the same as; or, in Add wines, `index`: the place in the call of an earlier wine it's the same as |
| `WINES_REQUIRED` | `cellar.wines.required` | None: Add wines with no wine |
| `WINES_TOO_MANY` | `cellar.wines.too_many` | `max`: 50 |
| `PRODUCER_TOO_LONG` | `cellar.producer.too_long` | `max`: 120 |
| `REGION_TOO_LONG` | `cellar.region.too_long` | `max`: 120 |
| `GRAPE_REQUIRED` | `cellar.grape.required` | None |
| `GRAPE_TOO_LONG` | `cellar.grape.too_long` | `max`: 120 |
| `GRAPES_DUPLICATE` | `cellar.grapes.duplicate` | None |
| `GRAPES_TOO_MANY` | `cellar.grapes.too_many` | `max`: 10 |
| `IDS_TOO_MANY` | `cellar.ids.too_many` | `max`: 50 |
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
| `IMPORT_TOO_MUCH` | `cellar.import.too_much` | `max`: 200000, in characters: an import's failure, not a refusal |
| `IMPORT_ALREADY_LISTED` | `cellar.import.already_listed` | None: an import's failure, not a refusal |
| `IMPORT_RUNNING` | `cellar.import.running` | None: another import of the account is running |
