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
    +NAME_MAX 120$
    +DESCRIPTION_MAX 2000$
    +OFFERS_MAX 20$
    +PHOTO_RULES FileRules$
    +create(id, account, content, languages, now)$ Listing
    +change(edit, languages) Boolean
    +rename(name, languages) Boolean
    +changeDescription(description, languages) Boolean
    +changeOffers(offers, languages) Boolean
    +changePhoto(key) Boolean
    +removePhoto() Boolean
  }
  class ListingContent {
    +TranslatedText? name
    +TranslatedText? description
    +List~Offer~ offers
  }
  class ListingEdit {
    +TranslatedText? name
    +TranslatedText? description
    +List~EditedOffer~ offers
  }
  class EditedOffer {
    <<sealed>>
    +Offer offer
  }
  class Kept {
    +Offer offer
  }
  class Added {
    +Offer offer
  }
  class Offer {
    +OfferId id
    +TranslatedText? label
    +Quantity? quantity
    +Int units
    +Money price
    +LABEL_MAX 80$
    +of(id, label, quantity, units, price)$ Offer
  }
  class Quantity {
    +Int amount
    +QuantityUnit unit
    +of(amount, unit)$ Quantity
  }
  class QuantityUnit {
    <<enum>>
    ML
    G
  }
  class TranslatedText {
    +TextId id
    +Map~Language, String~ values
    +of(id, values, max, tooLong)$ TranslatedText?
    +shownIn(language, languages) String?
    +languages Set~Language~
    +keeping(text, old, languages)$ TranslatedText?
  }
  Listing ..> ListingContent : create
  Listing ..> ListingEdit : change
  ListingEdit --> EditedOffer
  EditedOffer <|-- Kept
  EditedOffer <|-- Added
  ListingContent --> Offer
  Listing "1" --> "*" Offer
  Listing --> TranslatedText
  Offer --> Quantity
  Quantity --> QuantityUnit
```

Each change answers whether anything changed, so the service saves only when it did. `create` takes
the listing's `ListingContent`: its name, description and offers, as the product's form gives them.
`change` takes a `ListingEdit`, the same with each offer `Kept` or `Added`: it refuses everything
wrong with the edit at once, then applies `rename`, `changeDescription` and `changeOffers`, and
answers whether any of them changed something. Each of the three also refuses on its own when called
alone. Whether a text changed is a question of its values: a text sent again with the same values,
under a new id, is no change.

- **A listing may have no name and no offers.** Whether that's enough is the product's rule: a draft
  wine may lack both. What a product shows publicly is its own decision too, so draft or published is
  kept by the product, not here.
- **`TranslatedText`** is one text per language, with its id, a `TextId` from `shared`, as a listing
  and an offer have theirs. `listing` gives each new text its own id, `TextId.new(clock)`, as it
  gives a new offer its own (`FrontDoorTypes`, mapping the front door's input; see `application.md`): a text belongs to one field of one listing or offer. Each text is
  trimmed, and a blank one dropped, so a text with none at all is none. Its limit is the field's, passed in with its code:
  - a name up to 120 characters per language, `listing.name.too_long`;
  - a description up to 2,000, `listing.description.too_long`;
  - an offer's label up to 80, `listing.label.too_long`.

  `shownIn(language, languages)` answers the text in that language, or else in the account's other
  languages, in their order, the main one first; none when it has none of them. A text in a language
  the account no longer has never shows. It's stored in the module's `text` and `translation` tables.
- **A text is in the account's languages.** `create` and every change take the account's `Languages`,
  and refuse a text in another with `listing.language.unused`, on its language's field, such as
  `name.en`. A change keeps what the listing had in a language the account no longer has, hidden:
  `TranslatedText.keeping(text, old, languages)` is the new text with the old one's other languages
  added back, under the old text's id when there was one, so removing English from an account and
  adding it back loses nothing. A text cleared keeps its hidden languages too: a name `{pt, en}`,
  with English removed from the account and sent with no name, becomes `{en}`, which shows as none.
  A kept offer's label is kept the same way.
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
    text is the same, case and accents ignored, as sent: a translation hidden in a language the
    account no longer has doesn't tell two offers apart, so a change sending two such offers back as
    they show is refused until the seller tells them apart.
  - A listing has at most 20 offers: `listing.offers.too_many`, with `max`.
- **An offer's id lasts as long as the offer.** Orders and Stock will point at it. `changeOffers`
  takes every offer, each `Kept` (sent with its id) or `Added` (sent without): the kept ones keep
  their id, a kept id the listing doesn't have is refused with `listing.offer.not_found`, and one
  sent a second time with `listing.offer.repeated`, each on `offers[i].id`; the ones left out are
  dropped. `listing` gives an added offer its id, `OfferId.new(clock)`, before calling the domain,
  which has no clock; marking it `Added` is how the domain tells it from an id it doesn't hold.
- **Refusals name the input's field,** `name`, `description`, `offers`, `offers[i].label.pt`, so the
  product's use case can put them on its own request's fields: `cellar` sends the description as
  `notes`. The value types (`TranslatedText`, `Quantity`, `Offer`) refuse with a code, one fault at a
  time, `units` before `price`, and their caller names the field. A refusal of one part of the value
  names that part, as `InvalidValue`'s `at`, put below the field: a text too long is on its language's
  field, `name.pt`, the first language too long; an offer's units or price on `offers[i].units` or
  `offers[i].price`. `create` and the changes refuse what spans the listing, languages and offers,
  all together, as `Invalid` with a `FieldError` each.
- **`Quantity`** is above zero, in millilitres or grams (`QuantityUnit`, so as not to hide Kotlin's
  `Unit`), refused with `listing.quantity.invalid`.
- `changePhoto(key)` sets the photo's key, and `removePhoto()` clears it; each answers false when
  the photo was already that key, or already none.
- **`PHOTO_RULES`** are the photo's `FileRules`, `platform`'s: PNG, JPEG or WebP, up to 5 MB
  (5242880 bytes), refused with `listing.photo.wrong_type`, `listing.photo.too_large` and
  `listing.photo.not_uploaded`. `listing` never accepts a file itself: the product does, through
  `FileIntake`, with these rules.
