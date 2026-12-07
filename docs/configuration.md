# Configuration

Every setting the API reads from its environment, as Spring properties. A setting is added here in the
task that adds it, and its production value in `lume-infra` (its `docs/README.md` says where each comes
from).

| Setting | Holds | Production |
|---|---|---|
| `spring.datasource.url` | The database's JDBC address | The managed database, `lume` |
| `spring.datasource.username`, `spring.datasource.password` | `lume_app`, what requests and jobs run as | Terraform's Secret |
| `spring.flyway.user`, `spring.flyway.password` | `lume_owner`, what Flyway migrates as | Terraform's Secret |
| `lume.admin.api-key-hash` | The admin key's SHA-256, in lowercase hex (see `modules/identity/security.md`) | SOPS |
| `lume.email.sender` | `resend` or `smtp` (see `modules/notification/adapters.md`) | `resend` |
| `lume.email.from` | The sender | `lume <no-reply@lumeserve.com>` |
| `lume.email.resend-api-key` | Resend's API key | SOPS |
| `spring.mail.host`, `spring.mail.port` | The SMTP server, when the sender is `smtp` | Not set |
| `lume.web.sign-in-url` | Console's sign-in page | `https://console.lumeserve.com/sign-in` |
| `lume.web.allowed-origin` | The one origin CORS lets send the session cookie | `https://console.lumeserve.com` |
| `lume.web.cookie-domain` | The session cookie's domain; unset, the cookie is host-only | `.lumeserve.com` |
| `lume.files.bucket` | The public files bucket | `lume-files` |
| `lume.files.endpoint` | R2's S3 address, `https://<account id>.eu.r2.cloudflarestorage.com`, the bucket being in the EU jurisdiction | Terraform's output |
| `lume.files.access-key-id`, `lume.files.secret-access-key` | The bucket's R2 keys | Terraform's Secret |
| `lume.files.public-base-url` | Where public files are read | `https://files.lumeserve.com` |
| `sentry.dsn`, `sentry.environment` | Where errors go, and the environment's name | Terraform's Secret; `production` |
| `sentry.release` | The image's git commit | `SENTRY_RELEASE`, set in the image |
| `management.opentelemetry.tracing.export.otlp.endpoint` | Where traces go; unset, they go nowhere | Alloy, in the cluster, from LUME-77 |
| `lume.events.retry-cron` | Retry events' schedule; unset, every minute. The tests set `-`, which turns it off, and run the job themselves | Not set |
| `logging.structured.format.console` | `logstash` for JSON lines; unset, Spring's readable text | `logstash`, set in the image |

In the end-to-end tests the files settings point at RustFS, the email at Mailpit, the admin key's hash
at a fixed test key's, `lume.web.allowed-origin` at the test's Console address, and
`lume.web.cookie-domain` is unset. Locally, the same.
