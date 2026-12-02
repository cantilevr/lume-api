# account: test fixtures

```mermaid
classDiagram
  class AccountBuilder {
    <<test fixture>>
    +anAccount(@InAccount id, name, products, logo, whatsapp) Account
  }
  AccountBuilder ..> Account : open, then turnOn each product
  AccountBuilder ..> AccountRepository : insert
```

- `anAccount()` takes every argument with a default: a fresh id, a random name, no products, no logo
  and no WhatsApp. It writes inside a command, as the history trigger requires.
- `AccountRows` reads and writes the account table under each transaction mark, for the policies'
  tests.
