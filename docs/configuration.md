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
| `lume.oauth.issuer` | The OAuth issuer agents connect to, the API's own address, with no path; the MCP resource is it with `/mcp` (see `modules/identity/security.md`) | `https://api.lumeserve.com` |
| `lume.oauth.connect-url` | Console's page where a person allows an agent | `https://console.lumeserve.com/connect` |
| `lume.limits.people-per-minute` | A person's requests a minute, across every account, at least 1; unset, 600 (see `modules/platform/limits/limits.md`) | Not set |
| `lume.limits.agents-per-minute` | An account's agents' calls a minute, together, at least 1; unset, 300 (see `modules/platform/limits/limits.md`) | Not set |
| `lume.limits.anonymous-per-minute` | An anonymous caller's requests a minute, per address, at least 1; unset, 120 | Not set |
| `lume.limits.client-registrations-per-hour` | OAuth clients registered an hour, per address; unset, 100 | Not set |
| `lume.limits.agent-refreshes-per-hour` | Token refreshes an hour, per connection; unset, 60 | Not set |
| `lume.files.bucket` | The public files bucket | `lume-files` |
| `lume.files.private-bucket` | The private files bucket, with no public address: a seller's import files | `lume-files-private` |
| `lume.files.endpoint` | R2's S3 address, `https://<account id>.eu.r2.cloudflarestorage.com`, the bucket being in the EU jurisdiction | Terraform's output |
| `lume.files.access-key-id`, `lume.files.secret-access-key` | The buckets' R2 keys | Terraform's Secret |
| `lume.files.public-base-url` | Where public files are read | `https://files.lumeserve.com` |
| `sentry.dsn`, `sentry.environment` | Where errors go, and the environment's name | Terraform's Secret; `production` |
| `sentry.release` | The image's git commit | `SENTRY_RELEASE`, set in the image |
| `management.opentelemetry.tracing.export.otlp.endpoint` | Where traces go; unset, they go nowhere | Alloy, in the cluster, from LUME-77 |
| `lume.events.retry-cron` | Retry events' schedule; unset, every minute. The tests set `-`, which turns it off, and run the job themselves | Not set |
| `lume.commands.delete-old-cron` | Delete old commands' schedule; unset, daily at 03:15 UTC. The tests set `-` | Not set |
| `lume.events.delete-delivered-cron` | Delete delivered events' schedule; unset, daily at 03:30 UTC. The tests set `-` | Not set |
| `lume.links.sweep-dead-cron` | Delete dead links' schedule; unset, daily at 03:45 UTC. The tests set `-` | Not set |
| `lume.sessions.sweep-ended-cron` | Delete ended sessions' schedule; unset, daily at 04:00 UTC. The tests set `-` | Not set |
| `lume.logos.sweep-unused-cron` | Sweep unused logos' schedule; unset, daily at 04:15 UTC. The tests set `-` | Not set |
| `lume.photos.sweep-unused-cron` | Sweep unused photos' schedule; unset, daily at 04:30 UTC. The tests set `-` | Not set |
| `lume.cellar-files.sweep-unused-cron` | Sweep unused Cellar files' schedule; unset, daily at 04:45 UTC. The tests set `-` | Not set |
| `lume.limits.sweep-cron` | The rate limits' sweep; unset, every minute. The tests set `-` and sweep themselves | Not set |
| `lume.oauth.sweep-cron` | Delete dead OAuth data's schedule; unset, daily at 05:00 UTC. The tests set `-` | Not set |
| `lume.streams.timeout`, `lume.streams.heartbeat` | How long a stream lives, and how often it's pinged; unset, 30 minutes and 30 seconds. Tests set a short timeout | Not set |
| `lume.agent.base-url` | The AI model's OpenAI-compatible API, for imports (see `modules/cellar/application.md`) | `https://openrouter.ai/api/v1` |
| `lume.agent.api-key` | OpenRouter's API key | SOPS |
| `lume.agent.model` | The model imports use. It must read images, for label photos | A free vision model on OpenRouter, such as NVIDIA's Nemotron Nano VL, its exact id set in `lume-infra` |
| `lume.agent.timeout` | How long one call to the model may take; unset, 60 seconds | Not set |
| `lume.agent.max-characters` | The most text one import sends the model, every file's together; unset, 200,000 | Not set |
| `logging.structured.format.console` | `logstash` for JSON lines; unset, Spring's readable text | `logstash`, set in the image |

In the end-to-end tests the files settings point at RustFS, the email at Mailpit, the admin key's hash
at a fixed test key's, `lume.web.allowed-origin` at the test's Console address, and
`lume.web.cookie-domain` is unset, `lume.oauth.issuer` and `lume.oauth.connect-url` point at the
test's API and Console, and the limits are the defaults, which a test of the limits lowers. Locally,
the same.
