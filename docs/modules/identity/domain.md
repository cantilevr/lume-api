# identity: domain

The rules: people, memberships, links, sessions and roles. Pure Kotlin.

```mermaid
classDiagram
  class Person {
    +PersonId id
    +PersonName name
    +Email email
    +Language language
    +Instant createdAt
    +Long version
    +create(name, email, language, now)$ Person
    +changeLanguage(language) Boolean
  }
  class Membership {
    +MembershipId id
    +AccountId account
    +PersonId person
    +Role role
    +Instant createdAt
    +Long version
    +owner(account, person, now)$ Membership
  }
  class MagicLink {
    +MagicLinkId id
    +PersonId person
    +LinkPurpose purpose
    +Instant createdAt
    +TokenHash? tokenHash
    +Instant? issuedAt
    +Instant? expiresAt
    +Instant? usedAt
    +Instant? cancelledAt
    +Long version
    +request(person, purpose, now)$ MagicLink
    +issue(tokenHash, now)
    +use(now)
    +cancel(now)
    +isLive(now) Boolean
    +isDead(now) Boolean
  }
  class Session {
    +SessionId id
    +PersonId person
    +TokenHash tokenHash
    +String userAgent
    +Instant createdAt
    +Instant lastUsedAt
    +Instant? endedAt
    +Long version
    +open(person, tokenHash, userAgent, now)$ Session
    +touch(now) Boolean
    +end(now)
    +isActive(now) Boolean
  }
  class Token {
    <<value class>>
    +String value
    +generate()$ Token
    +hash() TokenHash
  }
  class TokenHash {
    <<value class>>
    +ByteArray value
  }
  class PersonName {
    <<value class>>
    +String value
    +of(raw)$ PersonName
  }
  class LinkPurpose {
    <<enum>>
    SIGN_IN
    INVITE
    +Duration lifetime
  }
  class Role {
    <<enum>>
    OWNER
    +grants(permission) Boolean
  }
  Person "1" --> "*" Membership
  Person "1" --> "*" MagicLink
  Person "1" --> "*" Session
  Membership --> Role
  MagicLink --> LinkPurpose
  MagicLink ..> TokenHash
  Session ..> TokenHash
  Token ..> TokenHash
```

- `PersonName` is 1 to 80 characters, trimmed. Its `toString()` prints `PersonName(***)`.
- A link is requested with no token. `issue` stores its token's hash and sets `expiresAt` from its
  purpose's lifetime. It can issue a link again while it's unused and uncancelled, replacing the token
  and restarting its lifetime, so an email that failed to send can be retried with a working link. Its
  lifetimes: 15 minutes to sign in, 7 days for an invite. It's live while issued, unused,
  uncancelled and unexpired; dead once used, cancelled or expired, or requested and never issued for
  over a day.
- `use` refuses a link that isn't live with `identity.link.invalid`, then marks it used. Saved with the
  version check, so of two simultaneous sign-ins with one token only one succeeds; the other's stale
  update is refused the same way.
- `touch` records a session as used, and answers true at most once an hour, so it's saved that rarely.
  A session is active until it ends, or until 30 days pass without use.
- A token is 32 random bytes; only its SHA-256 hash is ever stored.
- `OWNER` grants every permission, including those added later.
- `IdentityErrors`, in `domain/error/`, holds the module's codes, with `application.md`'s table.
