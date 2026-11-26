# notification: test fixtures

```mermaid
classDiagram
  class FakeEmailSender {
    <<test fixture>>
    +sent List~OutgoingEmail~
    +sentTo(email) List~OutgoingEmail~
  }
  FakeEmailSender ..|> EmailSender
```

- Replaces `ResendEmailSender` in every test but the adapter's own. A test reads only what was sent to
  its own person, with `sentTo`.
