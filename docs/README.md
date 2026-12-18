# lume-api docs

What concerns only the API. What concerns more than one repo is in `lume-backlog`.

| Doc | Holds |
|---|---|
| [Conventions](conventions.md) | How the API's code is written, and which tool enforces each rule |
| [Configuration](configuration.md) | Every setting the API reads from its environment |
| Patterns, under `patterns/` | The patterns every module follows, one file each |
| [Domain model](domain-model.md) | The conceptual ERD: every module's entities and how they link |
| [Modules](modules/README.md), one directory each | How the modules connect; then, per module, its README (what it offers and needs, and its use cases), one file per layer (domain, application, web, persistence with its tables, jobs), and one file per use case with its complete flow, kept matching the code |

## Patterns

| Pattern | Covers |
|---|---|
| [Modules](patterns/modules.md) | What a module is, how modules use each other, and how one is laid out inside |
| [Requests](patterns/requests.md) | Paths, bodies, headers, errors, rate limits and origins |
| [Paging](patterns/paging.md) | Cursors, the page's shape, sorting, totals and filters |
| [Authentication](patterns/authentication.md) | Actors, sessions, magic links, agents' connections and the admin key |
| [Permissions](patterns/permissions.md) | Permissions, roles, and how the API checks them |
| [Agents](patterns/agents.md) | What an agent may do, how a module adds its tools, and how a tool is made safe to repeat |
| [Tenancy](patterns/tenancy.md) | Which tables carry the account, row-level security, database roles, products that are off |
| [Commands](patterns/commands.md) | The dispatcher, services and transactions, the command log, idempotency, versions and undo |
| [Events](patterns/events.md) | What an event holds, and how it's published, delivered and handled |
| [Retention](patterns/retention.md) | Cleanups, how long things are kept, and closing an account |
| [Time](patterns/time.md) | Moments, local times and a venue's day |
| [Language](patterns/language.md) | A person's language, and translated content |
| [Money](patterns/money.md) | Amounts, VAT and rounding |
| [Live updates](patterns/live-updates.md) | How devices see changes as they happen |
| [Offline](patterns/offline.md) | What every endpoint does so a client can work offline |
| [Files](patterns/files.md) | How files are uploaded, accepted and read |
| [Logging](patterns/logging.md) | What a log line holds, levels, what is logged, personal data, errors to Sentry |
| [Tracing](patterns/tracing.md) | Spans, the trace id clients see, and traces that continue through events |
| [Metrics](patterns/metrics.md) | The health and metrics addresses, names and tags, what is measured, series, and what each alert reads |
| [Testing](patterns/testing.md) | Kinds of tests, how a test is written, the database, fakes, what a use case's tests cover, the contract, running |
