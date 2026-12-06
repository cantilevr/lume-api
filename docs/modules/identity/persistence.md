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
- The jobs' deletes each OR two indexes, so neither scans its table: `magic_link_dead` on
  `least(used_at, cancelled_at, expires_at)` and `magic_link_never_issued` on `created_at` where
  `issued_at is null`; `session_ended` on `ended_at` where it's set and `session_last_used` on
  `last_used_at`. Adding an interval to a timestamp isn't immutable, so no index can hold `deadSince`
  or `endedSince` itself: each delete compares the columns with cut-offs computed from now.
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
    +deleteDead(now) Int
  }
  class SessionRepository {
    <<interface>>
    +findByTokenHash(hash) Session?
    +lock(id) Session?
    +insert(session)
    +update(session) Boolean
    +deleteEnded(now) Int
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
- `deleteDead` and `deleteEnded` are the jobs' bulk deletes, answering how many rows went. Each
  repeats a domain rule (`MagicLink.deadSince`, `Session.endedSince`), so a test checks it deletes
  exactly what the domain would. `deleteDead` takes links whose `least(used_at, cancelled_at,
  expires_at)` is a day old, or never issued and created two days ago; `deleteEnded` takes sessions
  ended 30 days ago or last used 60 days ago. `deleteDead` locks its links in id order before deleting
  them, as `lockLinksOf` does, so it can't deadlock with a request locking a person's links.
