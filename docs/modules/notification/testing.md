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
```

- Replaces `ResendEmailSender` in every test but the adapter's own. A test reads only what was sent to
  its own person, with `sentTo`.
- `failNextTo(email)` makes the next send to that address throw, as Resend failing would.
- `TestDatabase` imports it into every Spring test (see `platform/testing/testing.md`).
