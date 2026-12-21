# notification: application

```mermaid
classDiagram
  class NotificationPermissions {
    <<object>>
    SIGN_IN_EMAILS_SEND
  }
  class LinkIssuer {
    <<Transactional>>
    +issue(link) IssuedLink? @OutsideAccount
  }
  class Recipients {
    <<ReadOnly>>
    +person(id) PersonSummary @OutsideAccount
    +accountName(@InAccount account) String
  }
  class EmailComposer {
    +compose(kind, to, values, issuedLink, authorization?) OutgoingEmail
  }
  class EmailTemplates {
    <<interface>>
    +render(kind, language, values) Rendered
  }
  class EmailSender {
    <<interface>>
    +send(email)
  }
  LinkIssuer ..> IdentityApi : issueLink
  Recipients ..> IdentityApi : person
  Recipients ..> AccountApi : get
  EmailComposer --> EmailTemplates
```

- `LinkIssuer.issue` is a short writing transaction outside any account; `IdentityApi.issueLink` joins
  it. It answers none when the link was cancelled meanwhile.
- `Recipients.accountName` reads in the account's own transaction, as `AccountApi.get` needs.
- `EmailComposer` fills the kind's template for the recipient's language, to their email, adding the `link` value:
  `lume.web.sign-in-url`, then `?authorization=` and its id when the event carries one, then
  `#token=` and the token (`SignInPage`). Sending happens outside any
  transaction.
- `SendSignInEmail` picks the kind from the link's purpose: a sign-in link's email is `SIGN_IN`, with
  the person's name; an invite's is `INVITE`, with the account's name too.
- `EmailTemplates` and `EmailSender` are ports; their adapters are in `adapters.md`.
- `NotificationPermissions` is in `application/permission/`. The module has no error codes of its own.
