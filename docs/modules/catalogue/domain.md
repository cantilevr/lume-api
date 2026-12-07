# catalogue: domain

The rules: the item, its offers and their value types. Pure Kotlin.

```mermaid
classDiagram
  class Item {
    +ItemId id
    +AccountId account
    +TranslatedText? name
    +TranslatedText? description
    +FileKey? photo
    +List~Offer~ offers
    +Instant createdAt
    +Long version
    +create(id, account, name, description, offers, now)$ Item
    +rename(name) Boolean
    +changeDescription(description) Boolean
    +changeOffers(offers) Boolean
    +changePhoto(key) Boolean
    +removePhoto() Boolean
  }
  class Offer {
    +OfferId id
    +TranslatedText? label
    +Quantity? quantity
    +Int units
    +Money price
    +of(id, label, quantity, units, price)$ Offer
  }
  class Quantity {
    +Int amount
    +Unit unit
    +of(amount, unit)$ Quantity
  }
  class Unit {
    <<enum>>
    ML
    G
  }
  class TranslatedText {
    +Map~Language, String~ values
    +of(values)$ TranslatedText?
  }
  Item "1" --> "*" Offer
  Item --> TranslatedText
  Offer --> Quantity
  Quantity --> Unit
```

Each change answers whether anything changed, so the service saves only when it did.

- **An item may have no name and no offers.** Whether that's enough is the product's rule: a draft
  wine may lack both. What a product shows publicly is its own decision too, so draft or published is
  kept by the product, not here.
- **`TranslatedText`** is one text per language. Empty texts are dropped, so a text with none at all
  is none. A missing language falls back to the account's main language, as `patterns/language.md`
  says, so a name typed once shows in every language. It's stored in the module's `text` and
  `translation` tables.
  - A name is up to 120 characters per language, refused with `catalogue.name.too_long`; a
    description up to 2,000, refused with `catalogue.description.too_long`.
- **An offer** is one way the item is sold, at one price:

  | Sold as | Label | Quantity | Units |
  |---|---|---|---|
  | A 750 ml bottle | None | 750 ML | 1 |
  | A case of six | None | 750 ML | 6 |
  | A magnum | "Magnum" | 1500 ML | 1 |
  | A glass | "Copo" | 150 ML | 1 |
  | A half portion | "Meia dose" | None | 1 |

  - The label is what people see, translated, and names the way it's sold. The quantity is the
    measure, which Stock and Orders will read. So the label stays on the offer, never on the quantity.
  - `units` is 1 or more, refused with `catalogue.offer.units_invalid`.
  - The price is `Money`, VAT included, above zero, refused with `catalogue.offer.price_invalid`.
  - Two offers on one item can't have the same label, quantity and units:
    `catalogue.offer.duplicate`.
- **An offer's id lasts as long as the offer.** Orders and Stock will point at it. `changeOffers`
  keeps the ids it's given, makes new ones for offers without one, and drops the ones left out.
- **`Quantity`** is above zero, in millilitres or grams, refused with `catalogue.quantity.invalid`.
- `changePhoto(key)` sets the photo's key, and `removePhoto()` clears it.
