# notification: test fixtures

```mermaid
classDiagram
  class FakeEmailSender {
    <<test fixture>>
    +sent List~OutgoingEmail~
    +sentTo(email) List~OutgoingEmail~
    +failNextTo(email)
  }
  FakeEmailSender ..|> EmailSender
  class FakeEmailSenderConfiguration {
    <<AutoConfiguration>>
  }
  FakeEmailSenderConfiguration ..> FakeEmailSender : imports
```

- Replaces `ResendEmailSender` and `SmtpEmailSender` in every test but the adapters' own. A test
  reads only what was sent to its own person, with `sentTo`.
- `failNextTo(email)` makes the next send to that address throw, as Resend failing would.
- It's in every Spring test: `FakeEmailSenderConfiguration`, a test-only auto-configuration listed in
  `src/test/resources/META-INF/spring/`'s `AutoConfiguration.imports`, imports it, and it stands only
  when `lume.email.sender` is `fake`, as the test configuration sets it (see
  `platform/testing/testing.md`).
