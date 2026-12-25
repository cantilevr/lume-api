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
    +PublicAddress? address
    +Languages languages
    +Instant openedAt
    +Long version
    +open(id, name, now)$ Account
    +changeDetails(name, whatsapp) Boolean
    +changeLogo(logo) Boolean
    +removeLogo() Boolean
    +turnOn(product) Boolean
    +turnOff(product) Boolean
    +claimAddress(address) Boolean
    +changeLanguages(languages) Boolean
    +removedLanguages List~Language~
    +turnedOn Set~Module~
    +turnedOff Set~Module~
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
  class PublicAddress {
    <<value class>>
    +String value
    +of(raw)$ PublicAddress
    +parse(raw)$ PublicAddress?
    +MIN$ 3
    +MAX$ 40
    +RESERVED$
    +SPEC_PATTERN$
  }
  Account --> AccountName
  Account --> PhoneNumber
  Account --> PublicAddress
```

Each change answers whether anything changed, so the service saves only when it did.

- `PhoneNumber.of` removes spaces, so the spec's pattern allows them, then accepts only international
  form, E.164's: a `+`, a first digit from 1 to 9, and 8 to 15 digits in all. `+351 912 345 678` is
  kept as `+351912345678`. Its `toString()` prints `PhoneNumber(***)`. `SPEC_PATTERN` is the same rule
  with spaces allowed anywhere, for the spec.
- `changeDetails(name, whatsapp)` sets both, `null` removing the WhatsApp, and answers whether either
  changed.
- `changeLogo(key)` sets the logo's key, and `removeLogo()` clears it; each answers whether it changed.
- `AccountName.of` trims, then refuses blank with `account.name.required` and over 80 characters
  with `account.name.too_long`.
- Only products can be on: `turnOn` refuses a module that isn't one, as a bug, since the web turns an
  unknown key into `account.product.invalid` before it gets there, with `Products.of(key)`: the
  product with that key, `InvalidValue(account.product.required)` for a blank key, or
  `InvalidValue(account.product.invalid)` with `product`, the key sent, for a key that's no module's
  or a base module's.
- `turnedOn` and `turnedOff` are the products turned on and off since the account was loaded, which
  the repository writes. A product turned off and on again is in neither.
- `Products.keys` is every product's key, in `Module`'s order.
- **`PublicAddress`** is the account's address on its public links, such as Cellar's
  `cellar.lumeserve.com/<address>`, and later Menu's. One per account, used by every product.
  `PublicAddress.of` trims and lowercases, then accepts 3 to 40 characters of lowercase letters,
  digits and single hyphens, not starting or ending with one: anything else, blank included, is
  `account.address.invalid`. lume's own words are refused with `account.address.reserved`: every
  `Module`'s key, and `www`, `api`, `admin`, `app`, `console`, `files`, `help`, `status`, `mail`,
  `static`, `assets`, `health` and `fail`, in `PublicAddress.RESERVED`. `PublicAddress.parse(raw)`
  answers none instead of refusing, for finding an account by an address typed in a link.
- **`languages`** are the account's languages, `shared`'s `Languages`: the languages its content is
  written in, the first its main one. An account opens with `Languages.DEFAULT`, Portuguese alone.
  `changeLanguages(languages)` sets them, order included, answering whether they changed.
  `removedLanguages` are the languages it had when loaded that it no longer has, which
  `LanguagesChanged` names.
- `claimAddress(address)` sets the address, answering whether it changed. Claiming a new one ends the
  old one. Being unique across lume is the database's to check, refused as `account.address.taken`.
