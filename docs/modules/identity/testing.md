# identity: test fixtures

```mermaid
classDiagram
  class PersonBuilder {
    <<test fixture>>
    +aPerson(email, name, language) TestPerson @OutsideAccount
    +anOwner(@InAccount account) TestPerson
    +makeOwner(@InAccount account, person TestPerson) Membership
    +removeMembership(@InAccount account, person TestPerson)
    +aRequestedLink(person TestPerson, purpose) MagicLinkId @OutsideAccount
    +cancelLink(link MagicLinkId) @OutsideAccount
  }
  class TestPerson {
    +Person person
    +PersonActor actor
  }
  class SessionBuilder {
    <<test fixture>>
    +signedIn(person TestPerson) Consumer~HttpHeaders~
    +signIn(person TestPerson, userAgent) Token
    +aLiveLink(person TestPerson, purpose) LiveLink
    +issueAgain(link MagicLinkId) Token
    +sessionOf(token) Session
    +withCookie(token)$ Consumer~HttpHeaders~
  }
  PersonBuilder ..> Person : create
  PersonBuilder ..> Membership : owner
  PersonBuilder ..> PersonRepository : insert
  PersonBuilder ..> MembershipRepository : insert
  PersonBuilder ..> MagicLinkRepository : insert, cancel
  SessionBuilder ..> PersonBuilder : aRequestedLink
  SessionBuilder ..> IdentityApi : issueLink
  SessionBuilder ..> SessionStore : signIn, for the session's token
  SessionBuilder ..> SessionRepository : sessionOf
```

- `aPerson()` takes every argument with a default: a random email and name, `pt`.
- `makeOwner(account, person)` adds an `OWNER` membership in the account to a person who exists.
  `removeMembership(account, person)` deletes it again, as removing a member will, for the test that
  the gate reads the role on every check.
- `aRequestedLink(person, purpose)` makes a requested link, a sign-in one by default, and publishes
  nothing, so `notification`'s listener never issues it behind the test's back; `cancelLink(link)`
  cancels it, as asking for a newer one would. Tests of issuing a link use these, not an invite.
- `anOwner(account)` makes a person and their `OWNER` membership. It takes an `AccountId`, so
  `identity`'s fixtures don't depend on `account`'s.
- `TestPerson.actor` is a `PersonActor` with a fresh session id and no session row: use case tests
  never read the session. A test that needs a real one, such as signing out, uses `SessionBuilder`.
- `IdentityFixtures` imports them with the fixtures `identity`'s own tests use: `InCommand` runs work
  inside a call, and in an account inside a fixture command, as `account`'s invite would call the
  front door; `LinkRows` reads a link's stored hash, marks a link used directly, for the front door's tests, holds
  an issue's transaction open for the test of an invite waiting on it, holds a sign-in request's
  transaction open (`requestingHeld`) for the tests of an invite or a second request waiting on it,
  and counts the sessions waiting behind it; `RequestedLinks` keeps every `SignInLinkRequested` whose
  transaction committed, and answers the latest in an account (`latestIn`) or for a person
  (`latestFor`), or all of a person's (`allFor`); `SweptRows` inserts links and sessions with any
  timestamps, through the repositories, and answers which of them are left, for the sweeps' tests.
- The sweeps' tests are `@Isolated`: each sweep deletes across the whole table, so it would take rows
  another test made dead on purpose.
- `DeclaredTestPermissions` declares the test module's permissions (`TestPermissions`): three for roles
  and one for each kind of actor. The gate's tests import it beside `IdentityFixtures`; other tests see
  only what the modules declare.
- `SessionBuilder.signedIn(person)` signs in the real way (a requested link, issued through
  `IdentityApi.issueLink`, then `SessionStore.signIn`) and answers a `Consumer<HttpHeaders>` that sets
  the `lume_session` cookie, for `RestTestClient`: `.headers(signedIn.signedIn(owner))`. `signIn(person)`
  answers the session's token instead, for a test that sends it itself, as the cookie (`withCookie`) or
  as `Authorization: Bearer`. `aLiveLink(person, purpose)` is an issued link and its token, for signing
  in through the use case; `issueAgain(link)` issues it again, leaving the old token with no link;
  `sessionOf(token)` reads the session back.
- `LinkRows.signingInHeld` holds a sign-in's transaction open, for the test of two simultaneous
  sign-ins with one token; `signingOutHeld` and `touchingHeld` hold a sign-out's or a touch's, for
  the tests of a touch and a sign-out, or two touches, waiting on each other; `changingLanguageHeld`
  holds a language change's, for the test of two changes waiting on each other.
- `AdminKey` holds the fixed test admin key, `lume-test-admin-key`, its header, and its hash, which
  the test configuration sets as `lume.admin.api-key-hash`. `AdminCallController` answers the call it sees
  at `/admin/fixture/call`, for the admin chain's tests.
