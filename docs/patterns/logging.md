# Logging

What the API writes to its log: the lines it writes to standard output, which Alloy sends to Grafana
Cloud. The command log in Postgres is another thing (see `commands.md`).

## Format

- In the cluster, each line is one JSON object, in Spring Boot's own structured logging, Logstash
  format. Locally, lines are Spring's usual readable text.
- Every field name is camelCase. Logstash's own fields are renamed in configuration:

  | Field | Was |
  |---|---|
  | `timestamp` | `@timestamp` |
  | `level` | |
  | `logger` | `logger_name` |
  | `thread` | `thread_name` |
  | `message` | |
  | `stackTrace` | `stack_trace` |

  `@version` and `level_value` are dropped.

## Context

Every line carries, as top-level fields, whichever of these apply. They're put in the MDC by
`LogContext`, a helper in `shared`, at each place that binds `CurrentCall`, and removed when that
scope ends.

| Field | Example | Set by |
|---|---|---|
| `actor` | `person:0193...`, `admin`, `system`, `anonymous` | `CallFilter`, for a request. `Listening` and `Jobs` set `system` |
| `useCase` | `identity:invites:issue`, its permission name | The dispatcher, for the length of the use case |
| `commandId` | `command:0193...` | The dispatcher, for commands |
| `accountId` | `account:0193...` | The dispatcher, when the command or query names its account. The invite sets it once it has found its account |
| `causedBy` | `command:0193...` | `Listening`, for a listener's command: the command whose event started it |
| `listener` | `sign-in-link` | `Listening`, while a listener runs |
| `job` | `sweep-unused-logos` | `Jobs`, while a job runs |
| `traceId`, `spanId` | | Micrometer Tracing (see Tracing) |

## Levels

| Level | Means | Examples |
|---|---|---|
| ERROR | Something failed that a person has to look at. Each one is a bug or an outage | An unexpected exception, answered with a 500; a job ending in an error; an event that has failed delivery 10 times; Resend refusing an email for good |
| WARN | Something unusual that the system handled, which could point to a problem if it keeps happening | An event delivery failed and will be retried; a stale claim was taken over; Resend answered 5xx and the email will be retried; a file failed its first-bytes check |
| INFO | The normal record of what happened | The lines below; startup and shutdown |
| DEBUG | Detail for working something out | Off in production |

- A refusal is never WARN or ERROR. It shows on the request's line, with its status and code.
- Only the code that decides the outcome writes ERROR: `ProblemHandler` for a request, `Listening`
  for an event, `Jobs` for a job. Code further down throws, and doesn't log the same failure on the
  way up.
- WARN doesn't alert. What needs watching becomes a metric with its own alert.

## What is logged

The machinery writes these lines. A use case adds its own only for something none of them shows.

| Line | Written by | Fields, beyond the context |
|---|---|---|
| One per request, when it ends | `RequestLogFilter`, in `shared` | `method`; `route`, the path's template, such as `/accounts/{accountId}/logo`; `status`; `code`, when refused; `durationMs` |
| One per event a listener handles | `Listening` | `event`, such as `SignInLinkRequested`; `outcome`: handled, skipped (product off) or failed; `attempt`; `durationMs` |
| One per job run | `Jobs` | `outcome`; `count`, the items it handled; `durationMs` |
| One per call to an outside service | That service's adapter, such as `resend/` | `service`; `operation`; `status`; `durationMs`; `externalId`, the service's own id when it returns one |

Not logged: health checks and metrics collection; each query or SQL statement; a separate line per
command, since the request's line and the command log cover it.

## Personal data

- Never in a line: emails, names, phone numbers; tokens and secrets; request and response bodies,
  headers and query strings; free text customers write; file contents. Ids are what lines carry.
- Personal values hide themselves: `Email`, `PersonName` and `Phone` print as `Email(***)` from
  `toString()`. JSON and jOOQ never use `toString()`.
- Text from outside our code can still carry personal data, such as Postgres's "Key (email)=(...)
  already exists" inside an exception. It leaves the API by two roads, each with its own check, both
  using one matching rule:
  - `LogMasking`, the hook Spring Boot's structured logging calls for each line, replaces anything
    shaped like an email or phone number in `message` and `stackTrace`.
  - `SentryMasking`, Sentry's `beforeSend`, does the same over the event's messages, exceptions and
    breadcrumbs, since Sentry builds its event from the exception, not from the log line.
- Sentry sends no request bodies, headers or IPs.

## Ids

- An id's `toString()` prints its kind and its UUID: `account:0193...`. The kind is the class name
  without `Id`, in kebab-case: `account`, `person`, `magic-link`, `command`. A Konsist rule checks
  every `...Id` class.
- JSON and jOOQ use `.value`. Code that builds a path or a URL from an id uses `.value` too.

## Errors

- Every ERROR line becomes a Sentry event, through Sentry's Logback appender. The context fields
  become its tags, and the INFO and WARN lines before it its breadcrumbs.
- Sentry's own capture of web exceptions, and its performance tracing, are off.
- Sentry's `release` is the image's git commit.
- The API's Sentry key is rate-limited in Sentry's project settings, so a looping bug can't use up
  the month's allowance.
- Locally there's no key, and nothing is sent.

## Tracing

- Every request is traced, through Micrometer Tracing and OpenTelemetry. Spans go to Alloy, which
  sends them to Grafana Cloud. Health checks and metrics collection aren't traced.
- The spans: the request; each use case, made by the dispatcher through Micrometer's Observation
  API and named after its use case; each SQL statement; each outgoing HTTP call.
- An incoming `traceparent` is ignored: the API starts its own trace. The response returns the
  trace id in `Lume-Trace-Id`, which clients show when something goes wrong.
- An event's header carries the publishing span's `traceparent`, so a listener's span continues
  the request's trace, even on a retry. A job run starts its own trace.

```mermaid
flowchart LR
  req[Request<br/>identity:invites:issue] --> cmd[Use case span<br/>commandId]
  cmd --> sql[SQL spans]
  cmd -->|event, with traceparent| lis[Listener<br/>causedBy = commandId]
  lis --> resend[Resend call<br/>externalId]
```
