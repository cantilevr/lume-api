# listing: test fixtures

```mermaid
classDiagram
  class ListingBuilder {
    <<test fixture>>
    +aListing(@InAccount account, name, description, offers, languages, photo) Listing
    +save(@InAccount account, listing) Boolean
    +delete(@InAccount account, listing)
    +load(@InAccount account, id) Listing?
    +loadAll(@InAccount account, ids) List~Listing~
    +anOffer(label, volumeMl, units, cents) Offer
    +aText(values) TranslatedText
  }
  ListingBuilder ..> ListingRepository : insert
```

- `aListing()` takes every argument with a default: a random Portuguese name, no description, one
  offer of 750 ml, 1 unit, 12.50 €, and the account's languages as `Languages.DEFAULT`, as
  `anAccount()`'s are: a test with English texts passes both, to the account and the listing. It makes
  the listing with `Listing.create` and writes it through `ListingRepository`, inside a fixture
  command, as the history trigger requires. `anOffer()` and `aText()` make the domain's `Offer` and
  `TranslatedText`, each with a fresh id; `aText()` holds a text to a label's limit, 80, the lowest,
  so it's valid in any field. A photo argument comes with the listing's photo. `save` and `delete`
  call the repository's `update` and `delete` inside a fixture command; `load` and `loadAll` read
  back through it.
- `ListingRows` reads and writes the tables under each transaction mark, for the policies' tests.
- `ListingFixtures` imports them with `platform`'s `InCommand`, so the front door's tests call it
  inside a command, as a product's use case does.
- `ListingCheckTest`, through the front door: `check` and `create` refuse the same inputs alike, the
  same refusal with the same codes on the same fields, for a value's rule and for one that spans the
  listing; `check` accepts what `create` accepts, and writes nothing.
