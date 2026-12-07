# catalogue: application

What the products call. `catalogue` has no use cases reached from the web, only its `Api` and a daily
job.

## The front door

```mermaid
classDiagram
  class CatalogueApi {
    <<interface>>
    +create(account, input) CatalogueItem
    +change(account, item, input) ItemChange
    +changePhoto(account, item, key) ItemChange
    +removePhoto(account, item) ItemChange
    +remove(account, item)
    +get(account, item) CatalogueItem
    +getAll(account, items) List~CatalogueItem~
    +photoRules FileRules
    +rules CatalogueRules
  }
  class ItemChange {
    +CatalogueItem item
    +Boolean changed
  }
  class CatalogueRules {
    +NAME_MAX 120
    +DESCRIPTION_MAX 2000
    +LABEL_MAX 40
    +OFFERS_MAX 20
    +codes CatalogueCodes
  }
  class ItemInput {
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
  class CatalogueItem {
    +ItemId id
    +TranslatedText? name
    +TranslatedText? description
    +String? photoUrl
    +List~CatalogueOffer~ offers
  }
  class CatalogueOffer {
    +OfferId id
    +TranslatedText? label
    +Quantity? quantity
    +Int units
    +Money price
  }
  CatalogueApi ..> ItemInput
  CatalogueApi ..> CatalogueItem
  ItemInput --> OfferInput
  CatalogueItem --> CatalogueOffer
```

- `TranslatedText` and `Quantity` are copied into the front door, with the same rules, as
  `patterns/modules.md` says for a value type other modules need. A test checks both copies refuse the
  same values. If Menu's own content later needs `TranslatedText` too, that's when to ask whether it
  moves to `shared`.
- **Every call joins the caller's transaction,** so a product's change and its item's are saved
  together, or not at all. None calls R2: the caller accepts a photo's file first, with `photoRules`
  and `platform`'s `FileIntake`, under `catalogue`'s prefix, and passes the accepted key.
- **`change` replaces the item as given.** Offers sent with an id keep it, offers without one are new,
  and offers left out are removed. An id the item doesn't have is refused with
  `catalogue.offer.not_found`.
- **`change` takes no version.** The product's own entity guards its item: every change to an item
  goes through the product's store, which updates its own row with the version check in the same
  transaction. The item's `version` still rises on every change, as every entity's does.
- `photoRules`: PNG, JPEG or WebP, up to 5 MB (5242880 bytes), with `catalogue.photo.wrong_type`,
  `too_large` and `not_uploaded`.
- **`ItemChange`** says whether the item changed, so the product's store writes its own row, raises its
  version and publishes its event only when something did. A change that changes nothing writes
  nothing, as `patterns/requests.md` says.
- **`CatalogueRules`** are the front door's copies of the limits, and `CatalogueCodes` of every code
  `catalogue` refuses with, so a product's controller lists them among its refusals and its spec
  schemas carry them. `CatalogueErrors` stays internal.
- **`catalogue`'s spec schemas** are declared by `catalogue`, in `adapter/web/CatalogueValueSchemas`,
  though it has no controller: `catalogue.name`, `catalogue.description`, `catalogue.label`,
  `catalogue.offer.units` (`minimum` 1, `x-codes` `catalogue.offer.units_invalid`),
  `catalogue.offer.volume` (`minimum` 1, `x-codes` `catalogue.quantity.invalid`), and the photo's
  `catalogue.photo.content_type` and `catalogue.photo.size`. A product's request fields refer to them.
- **Its refusals inside a transaction** are `Refused` with field errors named after the input's fields
  (see `domain.md`). An item whose version moved on while it was locked by its product can't happen;
  `update` answering false is a bug, failing loudly.
- **`getAll`** answers the items in the order asked; an id with no item is a bug, failing loudly,
  since a product only asks for items it points at.

## Services, permissions and the Api's implementation

```mermaid
classDiagram
  class CataloguePermissions {
    <<object>>
    PHOTOS_SWEEP
  }
  class ItemStore {
    <<Transactional>>
    -Clock clock
    +create(@InAccount account, input) Item
    +change(@InAccount account, id, input) ItemChange
    +changePhoto(@InAccount account, id, key) ItemChange
    +removePhoto(@InAccount account, id) ItemChange
    +remove(@InAccount account, id)
  }
  class ItemReader {
    <<ReadOnly>>
    +get(@InAccount account, id) Item
    +getAll(@InAccount account, ids) List~Item~
    +photosInUse(@InAccount account) Set~FileKey~
  }
  class ItemRepository {
    <<interface>>
    +find(id) Item?
    +findAll(ids) List~Item~
    +insert(item)
    +update(item)
    +delete(id)
  }
  class CatalogueApiImpl
  CatalogueApiImpl ..|> CatalogueApi
  CatalogueApiImpl --> ItemStore
  CatalogueApiImpl --> ItemReader
  ItemStore --> ItemRepository
  ItemReader --> ItemRepository
```

- `get` refuses a missing item with `catalogue.item.not_found`. `getAll` answers the items found, in
  the order asked.
- `remove` deletes the item, its offers and their texts. Its photo is left for the sweep.
- **Sweeping unused photos:** a daily job, with `catalogue:photos:sweep` held by the system, like
  the logo sweep: every file under `catalogue`'s prefix that no item points to, written a day or more
  ago, is deleted.

## Error codes

`CatalogueErrors` lives in `domain/error/`.

| Constant | Code | Params |
|---|---|---|
| `ITEM_NOT_FOUND` | `catalogue.item.not_found` | None |
| `NAME_TOO_LONG` | `catalogue.name.too_long` | `max`: 120 |
| `DESCRIPTION_TOO_LONG` | `catalogue.description.too_long` | `max`: 2000 |
| `LABEL_TOO_LONG` | `catalogue.label.too_long` | `max`: 40 |
| `OFFERS_TOO_MANY` | `catalogue.offers.too_many` | `max`: 20 |
| `OFFER_NOT_FOUND` | `catalogue.offer.not_found` | None |
| `OFFER_DUPLICATE` | `catalogue.offer.duplicate` | None |
| `OFFER_PRICE_INVALID` | `catalogue.offer.price_invalid` | None |
| `OFFER_UNITS_INVALID` | `catalogue.offer.units_invalid` | None |
| `QUANTITY_INVALID` | `catalogue.quantity.invalid` | None |
| `PHOTO_WRONG_TYPE` | `catalogue.photo.wrong_type` | `allowed`: the types |
| `PHOTO_TOO_LARGE` | `catalogue.photo.too_large` | `max`: 5242880, in bytes |
| `PHOTO_NOT_UPLOADED` | `catalogue.photo.not_uploaded` | None |
