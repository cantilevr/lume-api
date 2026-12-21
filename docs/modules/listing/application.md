# listing: application

What the products call. `listing` has no use cases reached from the web, only its `Api` and a daily
job.

## The front door

```mermaid
classDiagram
  class ListingApi {
    <<interface>>
    +create(account, listing, languages) ListingDetails
    +check(account, listing, languages)
    +change(account, listing, input, languages) ListingChange
    +changePhoto(account, listing, key) ListingChange
    +removePhoto(account, listing) ListingChange
    +remove(account, listing)
    +get(account, listing) ListingDetails
    +getAll(account, listings) List~ListingDetails~
    +nameOnlyIn(account, languages) List~ListingId~
    +photoRules FileRules
  }
  class ListingChange {
    +ListingDetails listing
    +Boolean changed
  }
  class ListingRules {
    <<object>>
    +NAME_MAX 120
    +DESCRIPTION_MAX 2000
    +LABEL_MAX 80
    +OFFERS_MAX 20
    +OFFERS "listing.offers"
  }
  class ListingCodes {
    <<object>>
    +LISTING_NOT_FOUND
    +NAME_TOO_LONG
    +...every code in the table below
  }
  class NewListing {
    +TranslatedText? name
    +TranslatedText? description
    +List~NewOffer~ offers
  }
  class NewOffer {
    +TranslatedText? label
    +Quantity? quantity
    +Int units
    +Money price
  }
  class ListingInput {
    +TranslatedText? name
    +TranslatedText? description
    +List~OfferInput~ offers
  }
  class OfferInput {
    +OfferId? id
    +TranslatedText? label
    +Quantity? quantity
    +Int units
    +Money price
  }
  class ListingDetails {
    +ListingId id
    +TranslatedText? name
    +TranslatedText? description
    +String? photoUrl
    +List~ListingOffer~ offers
  }
  class ListingOffer {
    +OfferId id
    +TranslatedText? label
    +Quantity? quantity
    +Int units
    +Money price
  }
  ListingApi ..> NewListing
  ListingApi ..> ListingInput
  NewListing --> NewOffer
  ListingApi ..> ListingDetails
  ListingInput --> OfferInput
  ListingDetails --> ListingOffer
```

- `TranslatedText` and `Quantity`, with `QuantityUnit`, are copied into the front door, with the
  same rules, as `patterns/modules.md` says for a value type other modules need. A test checks both
  copies refuse and keep the same values. The front door's `TranslatedText` holds the values alone,
  `of(values, max, tooLong)`, with no id: `listing` gives each text its id when it's saved. It has
  the domain's `shownIn(language, languages)` too, for a product's public views, and the test checks
  both copies show the same text. A product builds its texts with it, through `Fields`, so a text
  too long is refused on its request's field, `name.pt`, before `ListingApi` is called. If Menu's own content later needs `TranslatedText` too,
  that's when to ask whether it moves to `shared`.
- **`check(account, listing, languages)`** refuses a `NewListing` exactly as `create` would, and does
  nothing else: the same rules, through the same domain checks, with the same codes on the same
  fields, thrown as the same refusal. It writes nothing, gives nothing an id that's kept, and opens no
  transaction of its own: it joins the caller's, as every call does. `cellar`'s Add wines calls it for
  each wine before writing any, so one wine's refusal is told on its own and the rest are saved (see
  `cellar`'s `use-cases/add-wines.md`).
- **`create` takes a `NewListing`, `change` a `ListingInput`.** A new listing's offers are all new,
  so `NewOffer` has no id, and a product's add form has none to send.
- **Every call joins the caller's transaction,** so a product's change and its listing's are saved
  together, or not at all. None calls R2: the caller accepts a photo's file first, with `photoRules`
  and `platform`'s `FileIntake`, under `listing`'s prefix, and passes the accepted key.
- **`change` replaces the listing as given.** Offers sent with an id keep it, offers without one are new,
  and offers left out are removed. An id the listing doesn't have is refused with
  `listing.offer.not_found`.
- **`create` and `change` take the account's `Languages`** from the product, which reads them from
  `AccountApi`: `listing` reads no other module. A text in another language is refused, and one the
  listing had in a language the account no longer has is kept (see `domain.md`). `ListingDetails`
  holds every translation, hidden ones included; the apps show the account's languages only.
- **`change` takes no version.** The product's own entity guards its listing: every change to a listing
  goes through the product's store, which updates its own row with the version check in the same
  transaction. The listing's `version` still rises on every change, as every entity's does.
- `photoRules`: PNG, JPEG or WebP, up to 5 MB (5242880 bytes), with `listing.photo.wrong_type`,
  `too_large` and `not_uploaded`. They're the domain's `Listing.PHOTO_RULES`, which
  `ListingValueSchemas` reads too.
- **`changePhoto` and `removePhoto`** set and clear a listing's photo, as `change` does its content:
  `ListingStore` finds the listing, changes it, calls `update` only when something changed, and
  answers it with whether it did, which `ListingApiImpl` answers as `ListingChange`. Setting the key
  it already has, or removing none, changes nothing. A missing listing, or one in another account, is
  refused with `listing.not_found`.
- **`ListingChange`** says whether the listing changed, so the product's store writes its own row, raises its
  version and publishes its event only when something did. A change that changes nothing writes
  nothing, as `patterns/requests.md` says.
- **`ListingRules`** are the front door's copies of the limits, and `ListingCodes` of every code
  `listing` refuses with, so a product's controller lists them among its refusals and its spec
  schemas carry them. `ListingErrors` stays internal. Both are `object`s of `const val`s, read
  directly, not through `ListingApi`: `@Refuses` takes only constants,
  `@Refuses(ListingCodes.NAME_TOO_LONG, ...)`. A test checks `ListingCodes` holds exactly
  `ListingErrors`' codes and `ListingRules` the domain's limits. `ListingRules.OFFERS` names the
  offers' value type, which a product's request writes on its `offers` field as `x-value-type`, since
  offers have no schema of their own; `ListingValueSchemasTest` checks its `too_many` code is
  `OFFERS_TOO_MANY` (see `web.md`).
- **`listing`'s spec schemas** are declared by `listing` itself, though it has no controller (see
  `web.md`). A product's request fields refer to them.
- **Its refusals inside a transaction** are `Invalid`, with field errors named after the input's fields
  (see `domain.md`). They come in two steps: first the values the domain builds from the input, each
  offer through `Offer.of` (`offers[1].price`); then, once they're built, what spans the listing, from
  `Listing.create` or `Listing.change`, all together: a text in a language the account lacks
  (`offers[1].label.en`), an offer's id the listing doesn't hold or sent twice (`offers[1].id`), too
  many offers, or two alike (`offers`). A request with both kinds hears of the first only.
- A listing whose version moved on while it was locked by its product can't happen; `update`
  answering false is a bug, failing loudly.
- **`nameOnlyIn(account, languages)`** answers the listings whose name has a text in those languages
  and in no other, so a product finds what a language's removal leaves without a name: `cellar`
  unpublishes those wines (see `cellar`'s `application.md`).
- **`getAll`** answers the listings in the order asked; an id with no listing is a bug, failing loudly,
  since a product only asks for listings it points at.

## Services, permissions and the Api's implementation

```mermaid
classDiagram
  class ListingPermissions {
    <<object>>
    PHOTOS_SWEEP
  }
  class ListingStore {
    <<Transactional>>
    -Clock clock
    +create(@InAccount account, content, languages) Listing
    +check(@InAccount account, content, languages)
    +change(@InAccount account, id, edit, languages) Pair~Listing, Boolean~
    +changePhoto(@InAccount account, id, key) Pair~Listing, Boolean~
    +removePhoto(@InAccount account, id) Pair~Listing, Boolean~
    +remove(@InAccount account, id)
  }
  class ListingReader {
    <<ReadOnly>>
    +get(@InAccount account, id) Listing
    +getAll(@InAccount account, ids) List~Listing~
    +nameOnlyIn(@InAccount account, languages) List~ListingId~
    +photosInUse(@InAccount account) Set~FileKey~
  }
  class ListingRepository {
    <<interface>>
    +find(account, id) Listing?
    +findAll(account, ids) List~Listing~
    +insert(listing)
    +update(listing) Boolean
    +delete(listing)
    +photoKeys(account) Set~FileKey~
    +nameOnlyIn(account, languages) List~ListingId~
  }
  class ListingApiImpl
  class FrontDoorTypes {
    -FileStore files
    -Clock clock
    +content(NewListing) ListingContent
    +edit(ListingInput) ListingEdit
    +details(Listing) ListingDetails
  }
  ListingApiImpl ..|> ListingApi
  ListingApiImpl --> FrontDoorTypes
  ListingApiImpl --> ListingStore
  ListingApiImpl --> ListingReader
  ListingStore --> ListingRepository
  ListingReader --> ListingRepository
```

- **`FrontDoorTypes`**, beside `ListingApiImpl`, maps the front door's types to the domain's and back.
  It gives each new text and offer its id from the clock, and builds them through `Fields`, so
  their refusals name the input's fields. In an edit, an offer sent with its id is `Kept` with it,
  and one sent without is `Added` with a new one. Mapping back builds the front door's values through
  their `of`, so a stored value breaking today's rules fails loudly, as reading it in the
  repository already does. `ListingDetails.photoUrl` is the photo's public URL, built
  from its key with `FileStore.publicUrl`, like the logo's.
- `check` maps the `NewListing` with `FrontDoorTypes.content`, as `create` does, and
  `ListingStore.check` calls `Listing.create` on it and drops the result, calling no repository. So
  both steps of `create`'s refusals, the values and then what spans the listing, are `check`'s too,
  by the same code rather than a copy of it. `ListingStore.check` joins the caller's transaction,
  which must be in the same account, and, like `create`, writes nothing outside a command's. It is
  `@Transactional(noRollbackFor = [Invalid::class])`: a refusal leaves the caller's transaction to
  commit, so Add wines saves the wines `check` accepted beside the one it refused.
- `get`, `change` and `remove` refuse a missing listing, or one in another account, with
  `listing.not_found`. `getAll` is described above.
- `change` finds the listing, calls `Listing.change`, and calls `update` only when something
  changed; `ListingApiImpl` answers the listing with whether it changed, as `ListingChange`.
- `remove` deletes the listing, its offers and their texts. Its photo is left for the sweep.
- **Sweeping unused photos:** a daily job, with `listing:photos:sweep` held by the system, like
  the logo sweep: every file under `listing`'s prefix that no listing points to, written a day or more
  ago, is deleted.

## Error codes

`ListingErrors` lives in `domain/error/`.

| Constant | Code | Params |
|---|---|---|
| `LISTING_NOT_FOUND` | `listing.not_found` | None |
| `NAME_TOO_LONG` | `listing.name.too_long` | `max`: 120 |
| `DESCRIPTION_TOO_LONG` | `listing.description.too_long` | `max`: 2000 |
| `LABEL_TOO_LONG` | `listing.label.too_long` | `max`: 80 |
| `LANGUAGE_UNUSED` | `listing.language.unused` | `language`: the language sent, which isn't the account's |
| `OFFERS_TOO_MANY` | `listing.offers.too_many` | `max`: 20 |
| `OFFER_NOT_FOUND` | `listing.offer.not_found` | None |
| `OFFER_REPEATED` | `listing.offer.repeated` | None |
| `OFFER_DUPLICATE` | `listing.offer.duplicate` | None |
| `OFFER_PRICE_INVALID` | `listing.offer.price_invalid` | None |
| `OFFER_UNITS_INVALID` | `listing.offer.units_invalid` | None |
| `QUANTITY_INVALID` | `listing.quantity.invalid` | None |
| `PHOTO_WRONG_TYPE` | `listing.photo.wrong_type` | `allowed`: the types |
| `PHOTO_TOO_LARGE` | `listing.photo.too_large` | `max`: 5242880, in bytes |
| `PHOTO_NOT_UPLOADED` | `listing.photo.not_uploaded` | None |
