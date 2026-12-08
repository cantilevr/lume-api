# listing: domain

The rules: the listing, its offers and their value types. Pure Kotlin.

```mermaid
classDiagram
  class Listing {
    +ListingId id
    +AccountId account
    +TranslatedText? name
    +TranslatedText? description
    +FileKey? photo
    +List~Offer~ offers
    +Instant createdAt
    +Long version
    +create(id, account, name, description, offers, languages, now)$ Listing
    +rename(name, languages) Boolean
    +changeDescription(description, languages) Boolean
    +changeOffers(offers, languages) Boolean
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
    +of(values, max, tooLong)$ TranslatedText?
    +in(language, languages) String?
    +languages Set~Language~
    +keeping(old, languages) TranslatedText?
  }
  Listing "1" --> "*" Offer
  Listing --> TranslatedText
  Offer --> Quantity
  Quantity --> Unit
```

Each change answers whether anything changed, so the service saves only when it did.

- **A listing may have no name and no offers.** Whether that's enough is the product's rule: a draft
  wine may lack both. What a product shows publicly is its own decision too, so draft or published is
  kept by the product, not here.
- **`TranslatedText`** is one text per language. Each text is trimmed, and a blank one dropped, so a
  text with none at all is none. Its limit is the field's, passed in with its code:
  - a name up to 120 characters per language, `listing.name.too_long`;
  - a description up to 2,000, `listing.description.too_long`;
  - an offer's label up to 80, `listing.label.too_long`.

  `in(language, languages)` answers the text in that language, or else in the account's other
  languages, in their order, the main one first; none when it has none of them. A text in a language
  the account no longer has never shows. It's stored in the module's `text` and `translation` tables.
- **A text is in the account's languages.** `create` and every change take the account's `Languages`,
  and refuse a text in another with `listing.language.unused`, on its language's field, such as
  `name.en`. A change keeps what the listing had in a language the account no longer has, hidden:
  `keeping(old, languages)` is the new text with the old one's other languages added back, so removing
  English from an account and adding it back loses nothing.
- **An offer** is one way the listing is sold, at one price:

  | Sold as | Label | Quantity | Units |
  |---|---|---|---|
  | A 750 ml bottle | None | 750 ML | 1 |
  | A case of six | None | 750 ML | 6 |
  | A magnum | "Magnum" | 1500 ML | 1 |
  | A glass | "Copo" | 150 ML | 1 |
  | A half portion | "Meia dose" | None | 1 |

  - The label is what people see, translated, and names the way it's sold. The quantity is the
    measure, which Stock and Orders will read. So the label stays on the offer, never on the quantity.
  - `units` is 1 or more, refused with `listing.offer.units_invalid`.
  - The price is `Money`, VAT included, above zero, refused with `listing.offer.price_invalid`.
  - Two offers on one listing can't have the same label, quantity and units:
    `listing.offer.duplicate`, on the field `offers`. Two labels are the same when every language's
    text is the same, case and accents ignored.
  - A listing has at most 20 offers: `listing.offers.too_many`, with `max`.
- **An offer's id lasts as long as the offer.** Orders and Stock will point at it. `changeOffers`
  takes every offer with its id: the ones it's given are kept, ones the listing doesn't have are refused
  with `listing.offer.not_found`, on `offers[i].id`, and the ones left out are dropped. The service
  gives a new offer its id, `OfferId.new(clock)`, before calling the domain, which has no clock.
- **Refusals name the input's field,** `name`, `description`, `offers`, `offers[i].label.pt`, so the
  product's use case can put them on its own request's fields: `cellar` sends the description as
  `notes`.
- **`Quantity`** is above zero, in millilitres or grams, refused with `listing.quantity.invalid`.
- `changePhoto(key)` sets the photo's key, and `removePhoto()` clears it.
