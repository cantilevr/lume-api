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
    uuid id PK "with account_id"
    uuid account_id PK "another module's id, no foreign key"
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
    text user_agent "at most 512 characters, empty when none was sent"
    timestamptz created_at
    timestamptz last_used_at
    timestamptz ended_at
    bigint version
  }
```

| Table | Notes |
|---|---|
| `identity.person`, `identity.magic_link`, `identity.session` | Belong to no account: on the list of tables without `account_id`, with no policy |
| `identity.membership` | Has `account_id`, the standard policy, and `across_accounts` (`for select using (true)`), written in its migration: `identity`'s access-control data, read across accounts, and filtered by `identity`'s own queries. Its primary key is `(account_id, id)` and `(account_id, person_id)` is unique, as `tenancy.md` has every customer table's; an index on `person_id` serves the reads by person across accounts |

- Every update matches the `version`, as for every entity, and raises it. `PersonRepository.update`,
  `MagicLinkRepository.update` and `SessionRepository.update` answer whether a row matched; the
  store decides what a lost check means.
- `magic_link`'s token hash, `issued_at` and `expires_at` are all set or all empty, a check on the
  table. An index on `person_id` serves `lockLinksOf`.
- `role` keeps the enum's name (`OWNER`); `purpose` keeps `sign-in` or `invite`; `language` its key.

## The repositories

```mermaid
classDiagram
  class PersonRepository {
    <<interface>>
    +find(id) Person?
    +lock(id) Person?
    +findByEmail(email) Person?
    +lockByEmail(email) Person?
    +insert(person)
    +update(person) Boolean
  }
  class MembershipRepository {
    <<interface>>
    +find(account, person) Membership?
    +ownedAccountOf(person) AccountId?
    +accountsOf(person) List~AccountId~
    +ownersOf(accounts) Map~AccountId, List~Email~~
    +insert(membership)
  }
  class MagicLinkRepository {
    <<interface>>
    +lock(id) MagicLink?
    +findByTokenHash(hash) MagicLink?
    +lockLinksOf(person) List~MagicLink~
    +insert(link)
    +update(link) Boolean
    +deleteDead(now)
  }
  class SessionRepository {
    <<interface>>
    +findByTokenHash(hash) Session?
    +lock(id) Session?
    +insert(session)
    +update(session) Boolean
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

- `ownersOf(accounts)` reads the `OWNER` memberships of those accounts joined to their people, for
  their emails, ordered by account and email; `membership`'s `across_accounts` lets it read them
  outside any account.
- `deleteDead` and `deleteEnded` are the jobs' bulk deletes. Each repeats a domain rule (`MagicLink.isDead`,
  `Session.isActive`), so a test checks it deletes exactly what the domain would.
