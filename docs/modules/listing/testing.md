# listing: test fixtures

```mermaid
classDiagram
  class ListingBuilder {
    <<test fixture>>
    +aListing(@InAccount account, name, description, offers, photo) Listing
    +anOffer(label, volumeMl, units, cents) OfferInput
  }
  ListingBuilder ..> ListingRepository : insert
```

- `aListing()` takes every argument with a default: a random Portuguese name, no description, one
  offer of 750 ml, 1 unit, 12.50 €, and no photo. It writes inside a fixture command, as the history
  trigger requires.
- `ListingRows` reads and writes the tables under each transaction mark, for the policies' tests.
