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
    +isOpen Boolean
    +Instant deadSince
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
    +Instant expiresAt
    +Instant endedSince
    +open(person, tokenHash, userAgent, now)$ Session
    +isTouchDue(now) Boolean
    +touch(now) Boolean
    +end(now)
    +isActive(now) Boolean
  }
  class Token {
    <<value class>>
    +String value
    +generate()$ Token
    +parse(raw)$ Token?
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
  over a day. `deadSince` is when it died, the earliest of those, and `isDead(now)` is whether that
  is past; a link issued again dies from its new expiry.
- `use` refuses a link that isn't live with `Unauthenticated`, `identity.link.invalid`, then marks it used. Saved with the
  version check, so of two simultaneous sign-ins with one token only one succeeds; the other's stale
  update is refused the same way.
- `touch` records a session as used, and answers true at most once an hour, so it's saved that rarely;
  `isTouchDue` says whether it would, without changing it. A session is active until it ends, or until
  30 days pass without use: `expiresAt` is 30 days after its last recorded use. `end` takes only a
  session that hasn't ended, and fails loudly otherwise. `endedSince` is when it stopped being active,
  the earlier of `endedAt` and `expiresAt`, so a session signed out after it expired ended when it
  expired.
- A dead link is kept a day after `deadSince`, and a session 30 days after `endedSince`, then the
  daily jobs delete them (`KEPT_DEAD`, `KEPT_ENDED`).
- A session keeps the user agent it was opened with, cut to 512 characters; a request with none
  keeps an empty one.
- A token is 32 random bytes, written as base64url without padding (43 characters), for the link's
  fragment and the request that signs in. Its hash is the SHA-256 of the bytes, not of the text, and
  only the hash is ever stored. Neither prints itself: `Token(***)`, `TokenHash(***)`. `parse` answers
  a token only for text of that form, 43 base64url characters, and none otherwise.
- A link is open while it's unused and uncancelled. `issue` and `cancel` take only an open link, and
  fail loudly otherwise: a caller decides with `isOpen` first.
- `MagicLinkId` is in `shared`, since other modules pass it back (`issueLink`); `MembershipId` is the
  domain's own. Each entity's id is a UUIDv7 made at its creation moment.
- A person owns at most one account. Nothing in `identity` holds that rule: `account`'s invite
  upholds it, checking `accountOwnedBy` again under its lock on the email.
- `OWNER` grants every permission, including those added later. Which permissions a role may hold at
  all is `PermissionCatalogue.roles`, which the gate checks first (see `application.md`).
- `IdentityErrors`, in `domain/error/`, holds the module's codes, with `application.md`'s table.
