# Domain model

Every module's entities and how they link. Each entity's columns are in its module's persistence doc.

```mermaid
erDiagram
  ACCOUNT ||--o{ ACCOUNT_PRODUCT : "has on"
  ACCOUNT ||--o{ MEMBERSHIP : "has members"
  PERSON ||--o{ MEMBERSHIP : holds
  PERSON ||--o{ MAGIC_LINK : "signs in with"
  PERSON ||--o{ SESSION : has
  PERSON ||--o{ AGENT_CONNECTION : connects
  ACCOUNT ||--o{ AGENT_CONNECTION : "worked in by"
  AGENT_CLIENT ||--o{ AGENT_AUTHORIZATION : asks
  AGENT_CLIENT ||--o{ AGENT_CONNECTION : "connected through"
  AGENT_CONNECTION ||--o{ AGENT_TOKEN : "holds"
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
| AgentClient | `identity` | [identity: persistence](modules/identity/persistence.md) |
| AgentAuthorization | `identity` | [identity: persistence](modules/identity/persistence.md) |
| AgentConnection | `identity` | [identity: persistence](modules/identity/persistence.md) |
| AgentToken | `identity` | [identity: persistence](modules/identity/persistence.md) |
| Listing | `listing` | [listing: persistence](modules/listing/persistence.md) |
| Offer | `listing` | [listing: persistence](modules/listing/persistence.md) |
| Wine | `cellar` | [cellar: persistence](modules/cellar/persistence.md) |
| Import | `cellar` | [cellar: persistence](modules/cellar/persistence.md) |

- A membership links a person to an account in another module: it holds the account's id, with no
  foreign key.
- An account may have no members: it is opened before its owner is invited.
- An agent connection links a person, an account and the client the agent connected with: one
  account per connection, holding the account's id with no foreign key, as a membership does. An
  agent client belongs to no account; the same client, such as Claude, connects for many people.
- An agent authorization is a connection being asked for: it has no person or account until the
  person allows it, and then makes the connection.
- An account's logo is a file's key, not an entity.
- A wine's id is its listing's id: `cellar` points at it with no foreign key, since it's another module's table.
- An account's public address is a column of its own table, `account.public_address`, readable across
  accounts.
