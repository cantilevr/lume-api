# account: test fixtures

```mermaid
classDiagram
  class AccountBuilder {
    <<test fixture>>
    +anAccount(@InAccount id, name, products, logo, whatsapp, address, languages) Account
  }
  AccountBuilder ..> Account : open, then turnOn each product
  AccountBuilder ..> AccountRepository : insert
```

- `anAccount()` takes every argument with a default: a fresh id, a random name, no products, no logo,
  no WhatsApp, no address, and Portuguese alone. It writes inside a command, as the history trigger requires.
- `AccountRows` reads and writes the account table under each transaction mark, for the policies'
  tests. `planOfPage` answers how Postgres runs the page of every account, for the test of its index.
