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
  ResendEmailSender ..|> EmailSender
  MustacheEmailTemplates ..|> EmailTemplates
```

| Adapter | Package | Does |
|---|---|---|
| `SignInLinkListener` | `adapter/event/` | Through `Listening`, sends `SendSignInEmail` with the event's link, person, purpose and account |
| `ResendEmailSender` | `adapter/resend/` | Calls Resend's API with the email and its idempotency key. A failure throws, so the delivery is retried |
| `MustacheEmailTemplates` | `adapter/templates/` | Fills the built templates from `notification`'s resources with Mustache |

## Settings

| Setting | Holds |
|---|---|
| `lume.web.sign-in-url` | The web client's sign-in page, `https://app.lumeserve.com/sign-in`. The token goes after it, in the fragment |
| `lume.email.from` | `lume <no-reply@lumeserve.com>`. No reply-to |
| `lume.email.resend-api-key` | From the environment, through `lume-infra` |
