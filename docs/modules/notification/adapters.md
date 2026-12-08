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

- `ResendEmailSender` posts to `https://api.resend.com/emails` with the API key as a bearer token,
  the email's idempotency key as `Idempotency-Key`, `lume.email.from`, the address, the subject, the
  HTML and the text. `ResendConfig` makes it, only when `lume.email.sender` is `resend`, on a
  `RestClient` that waits 5 seconds to connect and 10 for the answer, over HTTP/1.1, with the
  observation registry, so the call is a span in the listener's trace.
- Every call writes its outside-call line through `OutsideCalls`: service `resend`, operation
  `send_email`, Resend's status, and Resend's id for the email as `external_id`. Any failure, a 4xx,
  a 5xx or no answer, is `failed` and thrown, so the delivery is retried, a WARN each time and an
  ERROR on the 10th. A 4xx won't mend by itself, but it's a bug or a broken setting either way,
  and retrying it does no harm.
- `SmtpEmailSender` sends the email as a UTF-8 MIME message, with the text and the HTML as alternatives,
  from `lume.email.from`, through Spring Boot's `JavaMailSender`. `SmtpConfig` makes it, only when
  `lume.email.sender` is `smtp`; Spring Boot makes the `JavaMailSender` only when `spring.mail.host` is
  set, so with `smtp` and no host the API doesn't start. It waits 5 seconds to connect and 10 for each
  read and write, as `application.yaml` sets.
- Every send writes its outside-call line through `OutsideCalls`: service `smtp`, operation
  `send_email`, no status and no external id. A failure is `failed` and thrown, as Resend's is.
- SMTP has no idempotency key, so a delivery retried after the server took the email sends it twice.
  It is only used in the end-to-end tests and locally, where a second copy does no harm.
- `SignInLinkListener`'s name is `notification:send-sign-in-email`.

## Settings

| Setting | Holds |
|---|---|
| `lume.web.sign-in-url` | The web client's sign-in page, `https://console.lumeserve.com/sign-in`. The token goes after it, in the fragment |
| `lume.email.sender` | `resend` in production, `smtp` in the end-to-end tests: which `EmailSender` is the bean |
| `lume.email.from` | `lume <no-reply@lumeserve.com>`. No reply-to |
| `lume.email.resend-api-key` | From the environment, through `lume-infra`, when the sender is `resend` |
| `spring.mail.host`, `spring.mail.port` | Mailpit's address, when the sender is `smtp` |
