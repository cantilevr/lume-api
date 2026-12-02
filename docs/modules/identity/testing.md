# identity: test fixtures

```mermaid
classDiagram
  class PersonBuilder {
    <<test fixture>>
    +aPerson(email, name, language) TestPerson @OutsideAccount
    +anOwner(@InAccount account) TestPerson
  }
  class TestPerson {
    +Person person
    +PersonActor actor
  }
  class SignedIn {
    +signedIn(person TestPerson)$ RequestPostProcessor
  }
  PersonBuilder ..> Person : create
  PersonBuilder ..> Membership : owner
  PersonBuilder ..> PersonRepository : insert
  PersonBuilder ..> MembershipRepository : insert
  SignedIn ..> MagicLinkRepository : inserts an issued link
  SignedIn ..> SessionStore : signIn, for the session's token
```

- `aPerson()` takes every argument with a default: a random email and name, `pt`.
- `anOwner(account)` makes a person and their `OWNER` membership. It takes an `AccountId`, so
  `identity`'s fixtures don't depend on `account`'s.
- `TestPerson.actor` is a `PersonActor` with a fresh session id and no session row: use case tests
  never read the session. A test that needs a real one, such as signing out, uses `signedIn`.
- `IdentityFixtures` imports them with the fixtures `identity`'s own tests use: `InCommand` runs work
  inside a call, and in an account inside a fixture command, as `account`'s invite would call the
  front door; `LinkRows` reads a link's stored hash, marks a link used until signing in does, holds
  an issue's transaction open for the test of an invite waiting on it, and counts the sessions
  waiting on a row lock; `RequestedLinks` keeps every `SignInLinkRequested` whose transaction
  committed.
- `signedIn(person)` signs in the real way: an issued link, then `SessionStore.signIn`. It sets the
  `lume_session` cookie on the request.
