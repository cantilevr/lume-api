# notification: adapters

```mermaid
classDiagram
  class SignInLinkListener {
    <<listener>>
    +on(SignInLinkRequested)
  }
  class ResendEmailSender {
    +send(email)
  }
  class MustacheEmailTemplates {
    +render(kind, language, values) Rendered
  }
  SignInLinkListener ..> Listening
  SignInLinkListener ..> Dispatcher : SendSignInEmail
  class SmtpEmailSender {
    +send(email)
  }
  ResendEmailSender ..|> EmailSender
  SmtpEmailSender ..|> EmailSender
  MustacheEmailTemplates ..|> EmailTemplates
```

| Adapter | Package | Does |
|---|---|---|
| `SignInLinkListener` | `adapter/event/` | Through `Listening`, sends `SendSignInEmail` with the event's link, person, purpose and account |
| `ResendEmailSender` | `adapter/resend/` | Calls Resend's API with the email and its idempotency key. A failure throws, so the delivery is retried |
| `SmtpEmailSender` | `adapter/smtp/` | Sends the same email over SMTP, for the end-to-end tests' Mailpit. A failure throws, as Resend's does |
| `MustacheEmailTemplates` | `adapter/templates/` | Fills the built templates from `notification`'s resources with Mustache, escaping values in the HTML only |

## Settings

| Setting | Holds |
|---|---|
| `lume.web.sign-in-url` | The web client's sign-in page, `https://app.lumeserve.com/sign-in`. The token goes after it, in the fragment |
| `lume.email.sender` | `resend` in production, `smtp` in the end-to-end tests: which `EmailSender` is the bean |
| `lume.email.from` | `lume <no-reply@lumeserve.com>`. No reply-to |
| `lume.email.resend-api-key` | From the environment, through `lume-infra`, when the sender is `resend` |
| `spring.mail.host`, `spring.mail.port` | Mailpit's address, when the sender is `smtp` |
