# lume-api docs

What concerns only the API. What concerns more than one repo is in `lume-backlog`.

| Doc | Holds |
|---|---|
| Conventions | How the API's code is written, and which tool enforces each rule |
| Patterns, under `patterns/` | The patterns every module follows, one file each |
| Domain model | The conceptual ERD: every module's entities and how they link |
| One per module | The module's class diagrams and the sequence diagrams of its flows, kept matching the code |

## Patterns

| Pattern | Covers |
|---|---|
| [Modules](patterns/modules.md) | What a module is, how modules use each other, and how one is laid out inside |
| [Requests](patterns/requests.md) | Paths, bodies, headers and errors |
| [Authentication](patterns/authentication.md) | Actors, sessions, magic links and the admin key |
| [Permissions](patterns/permissions.md) | Permissions, roles, and how the API checks them |
| [Tenancy](patterns/tenancy.md) | Which tables carry the account, row-level security, database roles, products that are off |
| [Commands](patterns/commands.md) | The dispatcher, services and transactions, the command log, idempotency, versions and undo |
| [Events](patterns/events.md) | What an event holds, and how it's published, delivered and handled |
| [Retention](patterns/retention.md) | Cleanups, how long things are kept, and closing an account |

Still to write: live updates, money, time, language, offline, and logging. For
logging, already decided: ids print with their kind, such as `wine:0193...`.
The other docs are not written yet.
