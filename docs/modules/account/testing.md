# account: test fixtures

```mermaid
classDiagram
  class AccountBuilder {
    <<test fixture>>
    +anAccount(@InAccount id, name, products) Account
  }
  AccountBuilder ..> Account : open, then turnOn each product
  AccountBuilder ..> AccountRepository : insert
```

- `anAccount()` takes every argument with a default: a fresh id, a random name, no products.
