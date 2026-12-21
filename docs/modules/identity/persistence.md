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

## OAuth's tables

```mermaid
erDiagram
  OAUTH_CLIENT ||--o{ CONNECTION : "connects through"
  PERSON ||--o{ CONNECTION : connects
  CONNECTION ||--o{ OAUTH_TOKEN : "holds, by connection_id"
  OAUTH_CLIENT {
    uuid id PK
    text client_id UK "the metadata document's URL, or lume-client- and a UUID"
    text kind "metadata-document or registered"
    text name "1 to 100 characters"
    text_array redirect_uris "1 to 10"
    timestamptz fetched_at "metadata documents only"
    timestamptz created_at
    timestamptz last_used_at
    bigint version
  }
  OAUTH_AUTHORIZATION {
    uuid id PK
    text client_id "the client's identifier, as oauth_client keeps it, no foreign key"
    text client_name
    text_array document_redirect_uris "a metadata document fetched at the start, or none"
    timestamptz document_fetched_at
    text redirect_uri
    text code_challenge
    text state "at most 1000 characters, or none"
    timestamptz created_at
    timestamptz expires_at
    uuid connection_id "set on approval, no foreign key"
    bytea code_hash UK "set on approval"
    timestamptz code_expires_at
    timestamptz used_at
    timestamptz denied_at
    bigint version
  }
  CONNECTION {
    uuid id PK "with account_id"
    uuid account_id PK "another module's id, no foreign key"
    uuid person_id FK
    uuid client_id FK
    text redirect_uri "the one its authorization used"
    timestamptz created_at
    timestamptz ended_at
    text end_reason "disconnected, revoked, refresh-reused or membership-gone"
    bigint version
  }
  OAUTH_TOKEN {
    uuid id PK
    uuid connection_id "no foreign key"
    text kind "access or refresh"
    bytea token_hash UK
    timestamptz created_at
    timestamptz expires_at
    timestamptz last_used_at "access tokens"
    timestamptz rotated_at "refresh tokens"
    bigint version
  }
```

| Table | Notes |
|---|---|
| `identity.oauth_client`, `identity.oauth_authorization`, `identity.oauth_token` | Belong to no account: on the list of tables without `account_id`, with no policy. An authorization has no account until it's approved, and a token is read by its hash before anyone knows the account, as a session is |
| `identity.connection` | Has `account_id`, the standard policy, and `across_accounts` (`for select using (true)`), written in its migration, as `membership`'s: the filter and the token endpoint read a connection by its token before the actor is known, outside any account. Its primary key is `(account_id, id)`; a unique index on `id` serves `findAcrossAccounts`, which reads by id alone outside any account, and holds the one row it expects; an index on `(account_id, created_at)` serves the list |

- `oauth_token` and `oauth_authorization` name their connection by `connection_id` alone, with no
  foreign key: a foreign key to `connection` must include `account_id` (see `tenancy.md`), and
  a table carrying `account_id` gets the standard policy, which would refuse the reads and writes
  these tables need outside any account. `ConnectionStore` deletes a connection's tokens itself,
  in the same transaction, whenever it ends or deletes the connection. Tokens whose connection is
  gone some other way, with a purged account, are deleted by the daily sweep (`deleteOrphaned`); a
  test checks none is left after it.
- `oauth_authorization` names its client by the client's identifier, not by `oauth_client`'s id:
  starting one is anonymous and saves no client. A metadata document fetched at the start is kept on
  the authorization (`document_redirect_uris`, `document_fetched_at`, both set or both empty), and
  Allow an authorization saves it into `oauth_client`.
- `oauth_authorization`'s `connection_id`, `code_hash` and `code_expires_at` are all set or all
  empty, a check on the table. `oauth_token`'s `last_used_at` is set only on `access` and
  `rotated_at` only on `refresh`, checks too. `connection`'s `ended_at` and `end_reason` are
  both set or both empty.
- `kind` and `end_reason` keep the lowercase forms above; `redirect_uris` is a `text[]`.
- Indexes: `oauth_token (connection_id)`, for a connection's tokens; `oauth_token (kind, expires_at)`,
  for the sweep; `oauth_authorization (least(used_at, denied_at, code_expires_at, expires_at))` and
  `oauth_authorization (connection_id)`; `oauth_client (last_used_at)`.
- An `connection` row is a customer row like any other: written only inside a command, so the
  history trigger records it (see `commands.md`). Its tokens, its authorization and its client
  aren't customer rows, so a token's rotation or touch is never a command, as a session's touch
  isn't.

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
  class OAuthClientRepository {
    <<interface>>
    +find(id) OAuthClient?
    +findByClientId(clientId) OAuthClient?
    +lockByClientId(clientId) OAuthClient?
    +upsertDocument(client) OAuthClient
    +insert(client)
    +update(client) Boolean
    +deleteUnused(now) Int
  }
  class AuthorizationRepository {
    <<interface>>
    +find(id) Authorization?
    +lock(id) Authorization?
    +findByCodeHash(hash) Authorization?
    +lockByCodeHash(hash) Authorization?
    +insert(authorization)
    +update(authorization) Boolean
    +deleteDead(now) Int
  }
  class ConnectionRepository {
    <<interface>>
    +find(account, id) Connection?
    +lock(account, id) Connection?
    +findAcrossAccounts(id) Connection?
    +listActive(account, now) List~ConnectionRow~
    +insert(connection)
    +update(connection) Boolean
    +deleteInactive(account, now) List~ConnectionId~
    +TABLE$ String
  }
  class OAuthTokenRepository {
    <<interface>>
    +findByHash(hash, kind) OAuthToken?
    +lock(id) OAuthToken?
    +insert(token)
    +update(token) Boolean
    +deleteOf(connections) Int
    +deleteExpired(now) Int
    +deleteOrphaned() Int
  }
  class ConnectionRow {
    +Connection connection
    +ClientName clientName
    +String redirectHost
    +PersonName personName
    +Instant lastUsedAt
  }
  class JooqPersonRepository
  class JooqMembershipRepository
  class JooqMagicLinkRepository
  class JooqSessionRepository
  class JooqOAuthClientRepository
  class JooqAuthorizationRepository
  class JooqConnectionRepository
  class JooqOAuthTokenRepository
  JooqOAuthClientRepository ..|> OAuthClientRepository
  JooqAuthorizationRepository ..|> AuthorizationRepository
  JooqConnectionRepository ..|> ConnectionRepository
  JooqOAuthTokenRepository ..|> OAuthTokenRepository
  ConnectionRepository ..> ConnectionRow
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
- `findAcrossAccounts(id)` reads a connection outside any account, through `across_accounts`, for
  the filter and the token endpoint. Every other method takes the account.
- `upsertDocument(client)` saves a metadata document's client by its `client_id`, `insert ... on
  conflict (client_id) do update` its name, redirect URIs and `fetched_at`, raising its version,
  and answers the row, so two
  people connecting the same client at once can't collide on its unique key. It never moves a
  document backwards: the update runs only when the saved `fetched_at` is older than the client's,
  and otherwise the saved row, locked by the conflict, is answered as it is.
- `findByHash(hash, kind)` reads a token of that kind only, so a refresh token's secret sent with
  `lume_at_`, or an access token's with `lume_rt_`, finds nothing.
- `listActive(account, now)` reads the account's connections that haven't ended and whose latest
  refresh token hasn't expired, each with its client's name, the host of its own redirect URI,
  its person's name, and its last use, the latest of its tokens' `last_used_at`, `rotated_at` and
  `created_at`; newest first. `identity` reads `person` and `oauth_client`, its own tables, in the same
  query.
- `deleteInactive(account, now)` deletes the account's connections that ended 30 days ago (by
  `ended_at`), or haven't ended and whose latest refresh token expired 30 days ago, or haven't ended,
  hold no refresh token, since their code was never exchanged, and were created 30 days ago; and
  answers their ids, whose tokens `ConnectionStore` deletes next with `deleteOf`, and whose change
  rows it then erases with `ChangeHistory.erase(account, ConnectionRepository.TABLE, ids)`, in the
  same transaction. `TABLE` is `"identity.connection"`, on the port since the core imports no jOOQ;
  a test checks it is `CONNECTION`'s qualified name. It repeats the
  domain's rule (`Connection.KEPT_INACTIVE`), so a test checks it deletes exactly what the domain
  would.
- `deleteExpired(now)` deletes access tokens and rotated refresh tokens expired a day ago. A rotated
  refresh token stays until its own expiry, so a reuse within its 30 days is still caught; a
  connection's latest refresh token is never taken here, and goes with its connection. It and
  `deleteOf` lock their tokens in id order before deleting them, so the sweep can't deadlock with
  ending a connection.
- `deleteOrphaned()` deletes tokens whose `connection_id` names no connection, reading
  `connection` through `across_accounts`.
- `deleteUnused(now)` deletes clients last used 90 days ago that no connection, nor any authorization
  still kept, names: an authorization started with an old registered client keeps it until Allow
  saves its use.
- `deleteDead(now)` deletes authorizations dead a day ago (`Authorization.deadSince`:
  `coalesce(least(used_at, denied_at, code_expires_at), expires_at)`), and a test checks it deletes
  exactly what the domain would. It also filters on the index's `least` of all four, which is never
  later, so the index serves.
