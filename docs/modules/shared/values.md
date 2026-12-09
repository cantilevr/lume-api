# Values

```mermaid
classDiagram
  class AccountId {
    <<value class>>
    +UUID value
    +new(clock)$ AccountId
  }
  class PersonId {
    <<value class>>
    +UUID value
    +new(clock)$ PersonId
  }
  class ListingId {
    <<value class>>
    +UUID value
    +new(clock)$ ListingId
  }
  class OfferId {
    <<value class>>
    +UUID value
    +new(clock)$ OfferId
  }
  class TextId {
    <<value class>>
    +UUID value
    +new(clock)$ TextId
  }
  class Money {
    +Long cents
    +Currency currency
    +of(cents, currency)$ Money
    +euros(cents)$ Money
  }
  class Currency {
    <<enum>>
    EUR
  }
  Money --> Currency
  class Email {
    <<value class>>
    +String value
    +MAX$ 254
    +of(raw)$ Email
  }
  class Language {
    <<enum>>
    PT
    EN
    +String key
    +of(raw)$ Language
  }
  class Languages {
    +List~Language~ values
    +Language main
    +DEFAULT$ Languages
    +of(values)$ Languages
    +has(language) Boolean
  }
  Languages --> Language
  class Module {
    <<enum>>
    ACCOUNT
    IDENTITY
    NOTIFICATION
    LISTING
    CELLAR
    MENU
    and the other products
    +String key
    +Boolean isProduct
  }
```

- Ids are value classes over a UUID. `new(clock)` makes a UUIDv7 holding the injected clock's time,
  through FasterXML's `java-uuid-generator`. The same holds for `platform`'s ids, such as
  `CommandId`.
- An id's `toString()` prints its kind and its UUID, such as `account:0193...`: the class name without
  `Id`, in kebab-case. JSON, jOOQ, paths and URLs use `.value` (see `patterns/logging.md`).
- `ListingId` and `OfferId` are `listing`'s, in `shared` because other modules point at them: a
  product's own entity at its listing (`cellar`'s wine), and later Orders and Stock at an offer.
- `TextId` is `listing`'s too, a translated text's id. No other module points at a text: it's in
  `shared` beside the other ids, so every id is made the same way in one place.
- **`Money`** is whole cents and a currency, as `patterns/money.md` says. `Currency` lists only `EUR`
  for now, so another currency is refused where the JSON is read, as any unknown enum value.
  `Money.of` refuses nothing else: whether an amount may be zero or negative is each use's rule, such
  as an offer's price above zero. In JSON it's `{"cents": 1250, "currency": "EUR"}`, both required;
  its spec schema is `money`, declared by `platform`. In Postgres it's a `bigint` and a `char(3)`,
  mapped by each repository.
- `Email.of` trims and lowercases, then refuses: blank with `email.required`, over 254 characters
  with `email.too_long` (`max`: 254), and anything not shaped `local@domain.tld` with
  `email.invalid`. Its `toString()` prints `Email(***)`.
- `Language.of` takes `pt` or `en`. It refuses null or blank with `language.required`, and anything
  else with `language.invalid`. In JSON a language is its key.
- **`Languages`** are an account's languages, in its order: one or two, each once. The first is its
  `main` language. `Languages.of` refuses none with `languages.required` and a language twice with
  `languages.duplicate`; `DEFAULT` is Portuguese alone. In JSON they're a list of keys.
- **`String.folded()`** is text compared with case and accents ignored: Unicode NFD, its marks
  removed, lowercased. `listing`'s offer labels and `cellar`'s grapes are told apart with it, in the
  domain; for grapes, `cellar.pt_primary`'s unique index is the last word.
- A value type holds only its own rules, such as `Email.MAX`; the web describes them for the spec
  (see `platform/web/openapi.md`). Their codes are `const val`s in `SharedErrors`, and a test checks
  each matches the name openapi.md's table gives the rule.
- A value type refuses by throwing `InvalidValue(code, params, at)`, since `shared` can't use
  `platform`'s refusals. `at`, none by default, is the part of the value refused, below its field: a
  translated text too long refuses at its language, `pt`, so the refusal is on `name.pt`. `ProblemHandler` answers it as a 422 with its code, like `Refused` (see
  `platform/error/errors.md`).
- `Module.key` is the lowercase name, such as `restaurant-apps`. `isProduct` marks the products; the
  others (`account`, `identity`, `notification`, `listing`) always run. It lists every product in
  `lume-backlog`'s Product lines: team, menu, cellar, floor, reservations, orders, kitchen, payments,
  invoicing, stock, crm, delivery, analytics and restaurant-apps. In JSON a module is its key.
