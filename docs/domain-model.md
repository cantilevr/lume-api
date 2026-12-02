# Domain model

Every module's entities and how they link. Each entity's columns are in its module's persistence doc.

```mermaid
erDiagram
  ACCOUNT ||--o{ ACCOUNT_PRODUCT : "has on"
  ACCOUNT ||--o{ MEMBERSHIP : "has members"
  PERSON ||--o{ MEMBERSHIP : holds
  PERSON ||--o{ MAGIC_LINK : "signs in with"
  PERSON ||--o{ SESSION : has
```

| Entity | Module | Columns |
|---|---|---|
| Account | `account` | [account: persistence](modules/account/persistence.md) |
| AccountProduct | `account` | [account: persistence](modules/account/persistence.md) |
| Person | `identity` | [identity: persistence](modules/identity/persistence.md) |
| Membership | `identity` | [identity: persistence](modules/identity/persistence.md) |
| MagicLink | `identity` | [identity: persistence](modules/identity/persistence.md) |
| Session | `identity` | [identity: persistence](modules/identity/persistence.md) |

- A membership links a person to an account in another module: it holds the account's id, with no
  foreign key.
- An account may have no members: it is opened before its owner is invited.
- An account's logo is a file's key, not an entity.
