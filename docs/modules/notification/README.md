# notification

The messages the API sends people. In Foundation, one: the email with a sign-in or invite link, sent
through Resend (over SMTP to Mailpit in the end-to-end tests) when `identity` publishes `SignInLinkRequested`. It has no tables: whether a link's email
went out shows in `identity`, as a link requested but never issued, and Resend keeps its own log.

| Part | Holds |
|---|---|
| [Domain](domain.md) | The outgoing email and the kinds of email |
| [Application](application.md) | The services and ports, permissions and errors |
| [Adapters](adapters.md) | The listener, the Resend and SMTP senders and the templates |
| [Emails](emails.md) | How emails are written in React Email and built into templates |
| [Test fixtures](testing.md) | `FakeEmailSender` |
| `use-cases/` | One file per use case |

## Use cases

| Use case | Kind | Started by | Permission, held by |
|---|---|---|---|
| [Send a sign-in email](use-cases/send-sign-in-email.md) | Command | `SignInLinkListener`, on `SignInLinkRequested` | `notification:sign-in-emails:send`, system |

It's outside any account, so it's neither claimed nor logged.

## What it offers other modules

Nothing: it only listens.

## What it needs

| From | Function | For |
|---|---|---|
| `identity` | `SignInLinkRequested` | Knowing an email is due |
| `IdentityApi` | `issueLink(link)` | The token to put in the email |
| `IdentityApi` | `person(id)` | The name, email and language to write to |
| `AccountApi` | `get(account)` | The account's name, for an invite |
