# Domain model

Every module's entities and how they link. Each entity's columns are in its module's persistence doc.

```mermaid
erDiagram
  ACCOUNT ||--o{ ACCOUNT_PRODUCT : "has on"
  ACCOUNT ||--o{ MEMBERSHIP : "has members"
  PERSON ||--o{ MEMBERSHIP : holds
  PERSON ||--o{ MAGIC_LINK : "signs in with"
  PERSON ||--o{ SESSION : has
  ACCOUNT ||--o{ LISTING : sells
  LISTING ||--o{ OFFER : "sold as"
  LISTING ||--o| WINE : "is, in cellar"
  ACCOUNT ||--o{ IMPORT : runs
  IMPORT ||--o{ WINE : drafted
```

| Entity | Module | Columns |
|---|---|---|
| Account | `account` | [account: persistence](modules/account/persistence.md) |
| AccountProduct | `account` | [account: persistence](modules/account/persistence.md) |
| Person | `identity` | [identity: persistence](modules/identity/persistence.md) |
| Membership | `identity` | [identity: persistence](modules/identity/persistence.md) |
| MagicLink | `identity` | [identity: persistence](modules/identity/persistence.md) |
| Session | `identity` | [identity: persistence](modules/identity/persistence.md) |
| Listing | `listing` | [listing: persistence](modules/listing/persistence.md) |
| Offer | `listing` | [listing: persistence](modules/listing/persistence.md) |
| Wine | `cellar` | [cellar: persistence](modules/cellar/persistence.md) |
| Import | `cellar` | [cellar: persistence](modules/cellar/persistence.md) |

- A membership links a person to an account in another module: it holds the account's id, with no
  foreign key.
- An account may have no members: it is opened before its owner is invited.
- An account's logo is a file's key, not an entity.
- A wine's id is its listing's id: `cellar` points at it with no foreign key, since it's another module's table.
- An account's public address is a column of its own table, `account.public_address`, readable across
  accounts.
