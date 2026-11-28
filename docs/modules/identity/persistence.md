# identity: persistence

The tables, and the repositories that read and write them.

## Tables

```mermaid
erDiagram
  PERSON ||--o{ MEMBERSHIP : holds
  PERSON ||--o{ MAGIC_LINK : "signs in with"
  PERSON ||--o{ SESSION : has
  PERSON {
    uuid id PK
    text name "1 to 80 characters"
    text email UK "lowercased"
    text language "pt or en"
    timestamptz created_at
    bigint version
  }
  MEMBERSHIP {
    uuid id PK
    uuid account_id "another module's id, no foreign key"
    uuid person_id FK
    text role "OWNER"
    timestamptz created_at
    bigint version
  }
  MAGIC_LINK {
    uuid id PK
    uuid person_id FK
    text purpose "sign-in or invite"
    timestamptz created_at
    bytea token_hash UK "none until issued"
    timestamptz issued_at
    timestamptz expires_at
    timestamptz used_at
    timestamptz cancelled_at
    bigint version
  }
  SESSION {
    uuid id PK
    uuid person_id FK
    bytea token_hash UK
    text user_agent
    timestamptz created_at
    timestamptz last_used_at
    timestamptz ended_at
    bigint version
  }
```

| Table | Notes |
|---|---|
| `identity.person`, `identity.magic_link`, `identity.session` | Belong to no account: on the list of tables without `account_id`, with no policy |
| `identity.membership` | Has `account_id`, the standard policy, and `across_accounts` (`for select using (true)`), written in its migration: `identity`'s access-control data, read across accounts, and filtered by `identity`'s own queries. `(account_id, person_id)` is unique |

- Every update matches the `version`, as for every entity.

## The repositories

```mermaid
classDiagram
  class PersonRepository {
    <<interface>>
    +find(id) Person?
    +findByEmail(email) Person?
    +insert(person)
    +update(person)
  }
  class MembershipRepository {
    <<interface>>
    +find(account, person) Membership?
    +ownedAccountOf(person) AccountId?
    +accountsOf(person) List~AccountId~
    +ownersOf(account) List~PersonId~
    +insert(membership)
  }
  class MagicLinkRepository {
    <<interface>>
    +find(id) MagicLink?
    +findByTokenHash(hash) MagicLink?
    +linksOf(person) List~MagicLink~
    +insert(link)
    +update(link)
    +deleteDead(now)
  }
  class SessionRepository {
    <<interface>>
    +findByTokenHash(hash) Session?
    +insert(session)
    +update(session)
    +deleteEnded(now)
  }
  class JooqPersonRepository
  class JooqMembershipRepository
  class JooqMagicLinkRepository
  class JooqSessionRepository
  JooqPersonRepository ..|> PersonRepository
  JooqMembershipRepository ..|> MembershipRepository
  JooqMagicLinkRepository ..|> MagicLinkRepository
  JooqSessionRepository ..|> SessionRepository
```

- `deleteDead` and `deleteEnded` are the jobs' bulk deletes. Each repeats a domain rule (`MagicLink.isDead`,
  `Session.isActive`), so a test checks it deletes exactly what the domain would.
