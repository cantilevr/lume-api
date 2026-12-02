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

- An email holds its link and when the link was issued, and its idempotency key is derived from them,
  `sign-in-email:<link's UUID>:<issued at, in microseconds since the epoch>`. It only stops Resend
  sending one request twice; nothing in the API repeats a request. Every delivery issues the link
  again, so it gets a new key, and the working link goes out. A send that Resend accepted but answered
  too late (past the 10-second read timeout) is therefore sent again: the person gets two emails, and
  only the second one's link works. That's rare, and accepted (agreed in LUME-45).
- Its `toString()` leaves out the address, the subject and the content: the content holds the token.
