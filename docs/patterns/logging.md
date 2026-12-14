# Logging

What the API writes to its log: the lines it writes to standard output, which Alloy sends to Grafana
Cloud. The command log in Postgres is another thing (see `commands.md`).

## Format

- In the cluster, each line is one JSON object, in Spring Boot's own structured logging, Logstash
  format. Locally, lines are Spring's usual readable text.
- The image turns it on (`LOGGING_STRUCTURED_FORMAT_CONSOLE=logstash` in the `Dockerfile`), and so
  do the tests, so they read the lines the cluster writes.
- Every field name is snake_case, as are the metrics' tags, so logs and metrics share one
  convention. Logstash's own fields keep their names: `@timestamp`, `level`, `logger_name`,
  `thread_name`, `message`, `stack_trace`. `@version` and `level_value` are dropped, and Micrometer's
  trace and span ids are put in the MDC as `trace_id` and `span_id`, in configuration.
- A line's own fields, such as the request line's `status`, are SLF4J key-value pairs, which the
  Logstash format writes as top-level fields.

## Context

Every line carries, as top-level fields, whichever of these apply. They're put in the MDC by
`LogContext`, a helper in `platform`, at each place that binds `CurrentCall` or runs a use case, and
removed when that scope ends.

| Field | Example | Set by |
|---|---|---|
| `actor` | `person:0193...`, `admin`, `system`, `anonymous` | `CallFilter`, for a request, into the scope `RequestBoundary` opened. `Listening` and `Jobs` set `system` |
| `use_case` | `identity:invites:issue`, its permission name | The dispatcher, for the length of the use case |
| `command_id` | `command:0193...` | The dispatcher, for commands |
| `account_id` | `account:0193...` | The dispatcher, when the command or query names its account. The invite sets it once it has found its account |
| `caused_by` | `command:0193...` | `Listening`, for a listener's command: the command whose event started it |
| `listener` | `sign-in-link` | `Listening`, while a listener runs |
| `job` | `sweep-unused-logos` | `Jobs`, while a job runs |
| `trace_id`, `span_id` | | Micrometer Tracing (see `tracing.md`) |

## Levels

| Level | Means | Examples |
|---|---|---|
| ERROR | Something failed that a person has to look at. Each one is a bug or an outage | An unexpected exception, answered with a 500; a job ending in an error; an event that has failed delivery 10 times; Resend refusing an email for good |
| WARN | Something unusual that the system handled, which could point to a problem if it keeps happening | An event delivery failed and will be retried; a stale claim was taken over; Resend answered 5xx and the email will be retried; a file failed its first-bytes check |
| INFO | The normal record of what happened | The lines below; startup and shutdown |
| DEBUG | Detail for working something out | Off in production |

- A refusal is never WARN or ERROR. It shows on the request's line, with its status and code. The
  one exception is a listener's command refused on its event's first delivery, a WARN, since no one
  else sees it, but for the refusals `modules/platform/event/events.md` lists.
- One place writes each kind of work's ERROR: `RequestBoundary` for a request, `Listening` for an
  event, `Jobs` for a job. Code further down throws, and doesn't log the same failure on the way up.
  For a request, `ProblemHandler` answers an exception thrown inside Spring MVC with the 500 and
  hands the failure to `RequestBoundary` as a request attribute; an exception that escapes a filter,
  `RequestBoundary` answers itself. Either way it writes the one ERROR.
- The scheduler's error handler, `LoggedFailures`, skips a failure `Jobs` has already written, and
  writes any other scheduled task's failure itself. It is also the listeners' executor's handler,
  skipping a failure `Listening` has written.
- WARN doesn't alert. What needs watching becomes a metric with its own alert.

## What is logged

The machinery writes these lines. A use case adds its own only for something none of them shows.

| Line | Written by | Fields, beyond the context |
|---|---|---|
| One per request, when it ends | `RequestBoundary`, in `platform` | `method`; `route`, the path's template, such as `/accounts/{accountId}/logo`, left out when no route matched; `status`; `code`, when refused, and `server.error` for a 500; `duration_ms` |
| One per event a listener handles: INFO; WARN when it fails, or is refused on its first attempt but for the refusals `events.md` lists; ERROR on its 10th failed attempt | `Listening` | `event`, such as `SignInLinkRequested`; `outcome`: handled, skipped (its command refused) or failed; `code`, when refused; `attempt`; `duration_ms` |
| One per job run, INFO when done and ERROR when it fails | `Jobs` | `outcome`; `count`, the items it handled, when the job returns it; `duration_ms` |
| One per call to an outside service | That service's adapter, such as `resend/` | `service`; `operation`; `outcome`: done or failed; `status`, when the service answered; `duration_ms`; `external_id`, the service's own id when it returns one |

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
    shaped like an email or phone number in `message` and `stack_trace`.
  - The rule: an email is anything shaped `local@domain.tld`; a phone number is an optional `+`, then
    9 to 15 digits with single spaces, dots or dashes between groups, touching no letter, digit or
    dash, so an id's groups are left alone. A run that starts as a date, `yyyy-mm-dd`, is left alone,
    and so are longer runs of digits. Epoch milliseconds (13 digits) are masked; that's accepted.
  - `SentryMasking`, Sentry's `beforeSend`, does the same over the event's messages, exceptions and
    breadcrumbs, since Sentry builds its event from the exception, not from the log line.
- Sentry sends no request bodies, headers, paths or IPs: `send-default-pii` is off, and
  `SentryMasking` drops the event's request, user and transaction name, and its `http` breadcrumbs,
  each of which can carry the path.

## Ids

- An id's `toString()` prints its kind and its UUID: `account:0193...`. The kind is the class name
  without `Id`, in kebab-case: `account`, `person`, `magic-link`, `command`. A Konsist rule checks
  every `...Id` class.
- JSON and jOOQ use `.value`. Code that builds a path or a URL from an id uses `.value` too.

## Errors

- Every ERROR line becomes a Sentry event, through Sentry's Logback appender. The context fields
  become its tags, and the INFO and WARN lines before it its breadcrumbs.
- Sentry's own capture of web exceptions never fires, since `ProblemHandler` answers every exception
  in Spring MVC first, and the rest never reach Spring MVC; its performance tracing is off. Its events carry `trace_id` as a tag, linking each error to
  its trace.
- Sentry's `release` is the image's git commit: `release.yml` passes it as the `REVISION` build
  argument, which the `Dockerfile` sets as `SENTRY_RELEASE`.
- The API's Sentry key is rate-limited in Sentry's project settings, so a looping bug can't use up
  the month's allowance.
- Locally there's no key, and nothing is sent.
