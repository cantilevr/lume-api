# account: domain

The rules: the account and its value types. Pure Kotlin.

```mermaid
classDiagram
  class Account {
    +AccountId id
    +AccountName name
    +FileKey? logo
    +PhoneNumber? whatsapp
    +Set~Module~ products
    +Instant openedAt
    +Long version
    +open(id, name, now)$ Account
    +changeDetails(name, whatsapp) Boolean
    +changeLogo(logo) Boolean
    +removeLogo() Boolean
    +turnOn(product) Boolean
    +turnOff(product) Boolean
  }
  class AccountName {
    <<value class>>
    +String value
    +of(raw)$ AccountName
  }
  class PhoneNumber {
    <<value class>>
    +String international
    +of(raw)$ PhoneNumber
  }
  Account --> AccountName
  Account --> PhoneNumber
```

Each change answers whether anything changed, so the service saves only when it did.

- `PhoneNumber.of` removes spaces, so the spec's pattern allows them, then accepts only international
  form: `+351 912 345 678` is kept as `+351912345678`.
