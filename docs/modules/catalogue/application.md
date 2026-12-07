# catalogue: application

What the products call. `catalogue` has no use cases reached from the web, only its `Api` and a daily
job.

## The front door

```mermaid
classDiagram
  class CatalogueApi {
    <<interface>>
    +create(account, input) CatalogueItem
    +change(account, item, input) CatalogueItem
    +changePhoto(account, item, key) CatalogueItem
    +removePhoto(account, item) CatalogueItem
    +remove(account, item)
    +get(account, item) CatalogueItem
    +getAll(account, items) List~CatalogueItem~
    +photoRules FileRules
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
- `photoRules`: PNG, JPEG or WebP, up to 5 MB (5242880 bytes).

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
    +change(@InAccount account, id, input) Item
    +changePhoto(@InAccount account, id, key) Item
    +removePhoto(@InAccount account, id) Item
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
| `OFFER_NOT_FOUND` | `catalogue.offer.not_found` | None |
| `OFFER_DUPLICATE` | `catalogue.offer.duplicate` | None |
| `OFFER_PRICE_INVALID` | `catalogue.offer.price_invalid` | None |
| `OFFER_UNITS_INVALID` | `catalogue.offer.units_invalid` | None |
| `QUANTITY_INVALID` | `catalogue.quantity.invalid` | None |
| `PHOTO_WRONG_TYPE` | `catalogue.photo.wrong_type` | `allowed`: the types |
| `PHOTO_TOO_LARGE` | `catalogue.photo.too_large` | `max`: 5242880, in bytes |
| `PHOTO_NOT_UPLOADED` | `catalogue.photo.not_uploaded` | None |
