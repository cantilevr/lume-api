# catalogue: test fixtures

```mermaid
classDiagram
  class ItemBuilder {
    <<test fixture>>
    +anItem(@InAccount account, name, description, offers, photo) Item
    +anOffer(label, volumeMl, units, cents) OfferInput
  }
  ItemBuilder ..> ItemRepository : insert
```

- `anItem()` takes every argument with a default: a random Portuguese name, no description, one
  offer of 750 ml, 1 unit, 12.50 €, and no photo. It writes inside a fixture command, as the history
  trigger requires.
- `ItemRows` reads and writes the tables under each transaction mark, for the policies' tests.
