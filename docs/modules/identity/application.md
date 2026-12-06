# identity: application

What the use cases call, and what the module offers other modules. Each use case's own classes are in
its file under `use-cases/`.

## The front door

```mermaid
classDiagram
  class IdentityApi {
    <<interface>>
    +accountOwnedBy(email) AccountId?
    +inviteOwner(account, email, name?, language)
    +accountsOf(person) List~AccountId~
    +ownersOf(accounts) Map~AccountId, List~Email~~
    +person(id) PersonSummary
    +issueLink(link) IssuedLink?
  }
  class PersonSummary {
    +PersonId id
    +PersonName name
    +Email email
    +Language language
  }
  class IssuedLink {
    +MagicLinkId link
    +String token
    +LinkPurpose purpose
    +Instant issuedAt
    +Instant expiresAt
  }
  class PersonName {
    <<value class, front door copy>>
    +String value
    +of(raw)$ PersonName
  }
  class LinkPurpose {
    <<enum, front door copy>>
    SIGN_IN
    INVITE
  }
  class SignInLinkRequested {
    <<Event>>
    +EventHeader header
    +PersonId person
    +MagicLinkId link
    +LinkPurpose purpose
    +AccountId? account
  }
  IdentityApi ..> PersonSummary
  IdentityApi ..> IssuedLink
```

`PersonName` and `LinkPurpose` are the front door's copies of the domain's, mapped by
`IdentityApiImpl` (see `modules.md`). `SignInLinkRequested` is a plain `Event`: it's raised outside any
account when someone asks for a link, and inside one by an invite, which sets `account`. `IssuedLink`
doesn't print its token.

The front door's `PersonName` also carries its codes, `REQUIRED` and `TOO_LONG`, for another module's
`@Refuses`, and its `MAX`, from which `IdentityValueSchemas` declares its `ValueSchema`,
`identity.person.name`, as a bean.

## Services, ports, permissions and the Api's implementation

```mermaid
classDiagram
  class IdentityPermissions {
    <<object>>
    SIGN_IN_LINKS_REQUEST
    SESSIONS_OPEN
    SESSIONS_END
    ME_VIEW
    ME_CHANGE_LANGUAGE
    LINKS_DELETE_DEAD
    SESSIONS_DELETE_ENDED
  }
  class PersonStore {
    <<Transactional>>
    -Clock clock
    +requestSignInLink(email) @OutsideAccount
    +changeLanguage(person, Change~Language~) Person @OutsideAccount
    +inviteOwner(@InAccount account, email, name?, language)
  }
  class PersonReader {
    <<ReadOnly>>
    +get(person) Person @OutsideAccount
    +accountOwnedBy(email) AccountId? @OutsideAccount
    +accountsOf(person) List~AccountId~ @OutsideAccount
    +ownersOf(accounts) Map~AccountId, List~Email~~ @OutsideAccount
    +roleIn(person, account) Role? @OutsideAccount
  }
  class LinkStore {
    <<Transactional>>
    -Clock clock
    +issue(link) Issued? @OutsideAccount
    +deleteDead() Int @OutsideAccount
  }
  class SessionStore {
    <<Transactional>>
    -Clock clock
    +signIn(token, userAgent, replacing?) Opened @OutsideAccount
    +signOut(session) @OutsideAccount
    +touch(session) Boolean @OutsideAccount
    +deleteEnded() Int @OutsideAccount
  }
  class SessionReader {
    <<ReadOnly>>
    +active(tokenHash) Session? @OutsideAccount, deciding with isActive
  }
  class PersonRepository {
    <<interface>>
  }
  class MembershipRepository {
    <<interface>>
  }
  class MagicLinkRepository {
    <<interface>>
  }
  class SessionRepository {
    <<interface>>
  }
  class PermissionCatalogue {
    <<platform>>
  }
  class IdentityApiImpl {
    +accountOwnedBy(email) AccountId?
    +inviteOwner(account, email, name?, language)
    +accountsOf(person) List~AccountId~
    +ownersOf(accounts) Map~AccountId, List~Email~~
    +person(id) PersonSummary
    +issueLink(link) IssuedLink?
    +allows(actor, account, permission) Boolean
    +granted(actor, account) Set~Permission~
  }
  PersonStore --> PersonRepository
  PersonStore --> MembershipRepository
  PersonStore --> MagicLinkRepository
  PersonStore --> EventPublisher
  PersonReader --> PersonRepository
  PersonReader --> MembershipRepository
  LinkStore --> MagicLinkRepository
  SessionStore --> MagicLinkRepository
  SessionStore --> SessionRepository
  SessionReader --> SessionRepository
  IdentityApiImpl --> PersonStore
  IdentityApiImpl --> PersonReader
  IdentityApiImpl --> LinkStore
  IdentityApiImpl --> PermissionCatalogue
  IdentityApiImpl ..|> IdentityApi
  IdentityApiImpl ..|> PermissionGate
```

- `inviteOwner` and `accountOwnedBy`, when called from `account`'s invite, join its transaction; their
  markers apply only when they open one themselves.
- `allows` grants a permission the actor's kind holds of its own, as `PermissionCatalogue.own` answers:
  for a person, their own and the anonymous ones, in any account or outside one.
  For a `PersonActor` in an account, it also reads their membership's role there with `roleIn`, on
  every check, and grants a role permission (`PermissionCatalogue.roles`) that the role grants. A
  permission no module declares is never granted.
- `granted` reads the same role and answers the role permissions it grants: every one, for `OWNER`.
  It's empty for an actor that isn't a person, and for a person with no membership in the account.
- `ownersOf(accounts)` answers each account's owners' emails, sorted, in one query; an account with no
  owner is left out. `account` calls it in a transaction outside any account of its own.
- `roleIn` answers the person's role in the account, or none when they have no membership there.
- `IdentityPermissions` is in `application/permission/`; `IdentityApiImpl` in `application/api/`.
- `inviteOwner` takes the person with the email as they are, or creates them with the name and
  language given; adds the `OWNER` membership if they have none in the account; cancels each of
  their open links; and requests an invite link. Its name may be none, as `account`'s invite allows
  for a person who exists: for a new person with none, it refuses with `Invalid`, field
  `person.name`, `identity.person.name.required`, the field named as `account`'s request has it.
- `requestSignInLink` and `inviteOwner` lock an existing person's row, then their links. The person's
  row is what makes two requests for one email, or a request and an invite, wait for each other: the link rows alone don't, since under Postgres's READ COMMITTED a waiting
  `select ... for update` never sees a link the other inserted, and a person may have none. Each reads
  the clock once its locks are held. `requestSignInLink` cancels each open link, and counts only
  sign-in links toward its one a minute.
- `changeLanguage` locks the person's row (`PersonRepository.lock`), resolves the change against
  their language, and updates the row only when it changed. Two changes at once wait for each other,
  and the last one wins, since the command states a fact and carries no version (see Versions in
  `commands.md`).
- `inviteOwner` locks the person's links (`select ... for update`) before cancelling them, and
  `LinkStore.issue` locks its link before issuing it, so an invite and an email being sent wait for
  each other instead of one losing its version check.
- `LinkStore.issue` answers `Issued`, the link and its new `Token`, which `IdentityApiImpl` maps to
  `IssuedLink`; or none when the link is cancelled, used or gone.
- `SessionStore.signIn` finds the link by the token's hash, `use`s it and saves it with the version
  check, without a lock: of two simultaneous sign-ins with one token, the second's update waits for
  the first's row and then matches nothing, and is refused as `identity.link.invalid`, like a used
  link. With `replacing`, the session the browser was signed in with, it ends that session too, as
  `signOut` would. It answers `Opened`, the session's new `Token` and when it expires.
- `signOut` and `touch` lock the session row (`SessionRepository.lock`) and decide again under it, so
  two requests crossing the hour together, or a touch and a sign-out, wait for each other: the second
  touch finds it's no longer due, and a touch never writes back a session that was ended meanwhile.
  `signOut` ends a session that hasn't ended, and does nothing to one that has. `touch` answers
  whether it recorded the use.
- An update that loses its version check is a bug, not a refusal: the store fails loudly. The locks
  above keep it from happening.

## Views

```mermaid
classDiagram
  class MeView {
    +PersonId id
    +String name
    +Email email
    +Language language
  }
```

## Error codes

| Constant | Code | Params |
|---|---|---|
| `EMAIL_UNKNOWN` | `identity.email.unknown` | None |
| `LINK_TOO_SOON` | `identity.link.too_soon` | `retryAfter`: seconds |
| `LINK_INVALID` | `identity.link.invalid` | None |
| `NAME_TOO_LONG` | `identity.person.name.too_long` | `max`: 80 |
| `NAME_REQUIRED` | `identity.person.name.required` | None |
