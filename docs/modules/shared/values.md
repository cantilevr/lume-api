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
  class Email {
    <<value class>>
    +String value
    +of(raw)$ Email
  }
  class Language {
    <<enum>>
    PT
    EN
    +String key
    +of(raw)$ Language
  }
  class ValueSchema {
    +String name
    +Int? minLength
    +Int? maxLength
    +String? format
    +String? pattern
    +List~String~? values
  }
  Email --> ValueSchema : schema
  Language --> ValueSchema : schema
  class Module {
    <<enum>>
    ACCOUNT
    IDENTITY
    NOTIFICATION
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
- `Email.of` trims and lowercases, then refuses: blank with `email.required`, over 254 characters
  with `email.too_long` (`max`: 254), and anything not shaped `local@domain.tld` with
  `email.invalid`. Its `toString()` prints `Email(***)`.
- `Language.of` takes `pt` or `en`. It refuses null or blank with `language.required`, and anything
  else with `language.invalid`. In JSON a language is its key.
- Each value type's companion holds its `ValueSchema`, the rules `of` checks: `email` has
  `maxLength: 254` and `format: email`, `language` has `values: [pt, en]`. `platform` writes each one
  into the spec (see `platform/web/openapi.md`). Their codes are `const val`s in `SharedErrors`, and a
  test checks each matches the name openapi.md's table gives the rule.
- A value type refuses by throwing `InvalidValue(code, params)`, since `shared` can't use `platform`'s
  refusals. `ProblemHandler` answers it as a 422 with its code, like `Refused` (see
  `platform/error/errors.md`).
- `Module.key` is the lowercase name, such as `restaurant-apps`. `isProduct` marks the products; the
  others (`account`, `identity`, `notification`) always run. It lists every product in
  `lume-backlog`'s Product lines: team, menu, cellar, floor, reservations, orders, kitchen, payments,
  invoicing, stock, crm, delivery, analytics and restaurant-apps. In JSON a module is its key.
