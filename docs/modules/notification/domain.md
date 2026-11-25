# notification: domain

```mermaid
classDiagram
  class OutgoingEmail {
    +Email to
    +String subject
    +String html
    +String text
    +MagicLinkId link
    +Instant issuedAt
    +idempotencyKey() String
  }
  class EmailKind {
    <<enum>>
    SIGN_IN
    INVITE
  }
```

- An email holds its link and when the link was issued, and its idempotency key is derived from them: a retry of the same
  attempt keeps it, so Resend sends once; a link issued again gets a new one, so the working link goes
  out.
