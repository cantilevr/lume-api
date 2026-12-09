# listing: application

What the products call. `listing` has no use cases reached from the web, only its `Api` and a daily
job.

## The front door

```mermaid
classDiagram
  class ListingApi {
    <<interface>>
    +create(account, input, languages) ListingDetails
    +change(account, listing, input, languages) ListingChange
    +changePhoto(account, listing, key) ListingChange
    +removePhoto(account, listing) ListingChange
    +remove(account, listing)
    +get(account, listing) ListingDetails
    +getAll(account, listings) List~ListingDetails~
    +nameOnlyIn(account, languages) List~ListingId~
    +photoRules FileRules
    +rules ListingRules
  }
  class ListingChange {
    +ListingDetails listing
    +Boolean changed
  }
  class ListingRules {
    +NAME_MAX 120
    +DESCRIPTION_MAX 2000
    +LABEL_MAX 80
    +OFFERS_MAX 20
    +codes ListingCodes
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
  ListingApi ..> ListingInput
  ListingApi ..> ListingDetails
  ListingInput --> OfferInput
  ListingDetails --> ListingOffer
```

- `TranslatedText` and `Quantity` are copied into the front door, with the same rules, as
  `patterns/modules.md` says for a value type other modules need. A test checks both copies refuse the
  same values. If Menu's own content later needs `TranslatedText` too, that's when to ask whether it
  moves to `shared`.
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
  `too_large` and `not_uploaded`.
- **`ListingChange`** says whether the listing changed, so the product's store writes its own row, raises its
  version and publishes its event only when something did. A change that changes nothing writes
  nothing, as `patterns/requests.md` says.
- **`ListingRules`** are the front door's copies of the limits, and `ListingCodes` of every code
  `listing` refuses with, so a product's controller lists them among its refusals and its spec
  schemas carry them. `ListingErrors` stays internal.
- **`listing`'s spec schemas** are declared by `listing`, in `adapter/web/ListingValueSchemas`,
  though it has no controller: `listing.name`, `listing.description`, `listing.label`,
  `listing.offer.units` (`minimum` 1, `x-codes` `listing.offer.units_invalid`),
  `listing.offer.volume` (`minimum` 1, `x-codes` `listing.quantity.invalid`), and the photo's
  `listing.photo.content_type` and `listing.photo.size`. A product's request fields refer to them.
- **Its refusals inside a transaction** are `Invalid`, with field errors named after the input's fields
  (see `domain.md`). A listing whose version moved on while it was locked by its product can't happen;
  `update` answering false is a bug, failing loudly.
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
    +create(@InAccount account, input, languages) Listing
    +change(@InAccount account, id, input, languages) ListingChange
    +changePhoto(@InAccount account, id, key) ListingChange
    +removePhoto(@InAccount account, id) ListingChange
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
    +delete(id)
    +photoKeys() Set~FileKey~
    +nameOnlyIn(languages) List~ListingId~
  }
  class ListingApiImpl
  ListingApiImpl ..|> ListingApi
  ListingApiImpl --> ListingStore
  ListingApiImpl --> ListingReader
  ListingStore --> ListingRepository
  ListingReader --> ListingRepository
```

- `get` refuses a missing listing with `listing.not_found`. `getAll` is described above.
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
| `OFFER_DUPLICATE` | `listing.offer.duplicate` | None |
| `OFFER_PRICE_INVALID` | `listing.offer.price_invalid` | None |
| `OFFER_UNITS_INVALID` | `listing.offer.units_invalid` | None |
| `QUANTITY_INVALID` | `listing.quantity.invalid` | None |
| `PHOTO_WRONG_TYPE` | `listing.photo.wrong_type` | `allowed`: the types |
| `PHOTO_TOO_LARGE` | `listing.photo.too_large` | `max`: 5242880, in bytes |
| `PHOTO_NOT_UPLOADED` | `listing.photo.not_uploaded` | None |
