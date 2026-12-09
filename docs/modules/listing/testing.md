# listing: test fixtures

```mermaid
classDiagram
  class ListingBuilder {
    <<test fixture>>
    +aListing(@InAccount account, name, description, offers, languages) Listing
    +anOffer(label, volumeMl, units, cents) Offer
    +aText(values) TranslatedText
  }
  ListingBuilder ..> ListingRepository : insert
```

- `aListing()` takes every argument with a default: a random Portuguese name, no description, one
  offer of 750 ml, 1 unit, 12.50 €, and the account's languages as Portuguese and English. It makes
  the listing with `Listing.create` and writes it through `ListingRepository`, inside a fixture
  command, as the history trigger requires. `anOffer()` and `aText()` make the domain's `Offer` and
  `TranslatedText`, each with a fresh id. A photo argument comes with the listing's photo.
- `ListingRows` reads and writes the tables under each transaction mark, for the policies' tests.
