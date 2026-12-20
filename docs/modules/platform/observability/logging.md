# Logging

```mermaid
classDiagram
  class LogField {
    <<enum>>
    ACTOR
    USE_CASE
    COMMAND_ID
    ACCOUNT_ID
    CAUSED_BY
    LISTENER
    JOB
    TOOL
    +String key
  }
  class LogContext {
    <<object>>
    +with(fields Map~LogField, Any~, block) T
    +put(field LogField, value Any)
  }
  LogContext ..> LogField
  class RequestBoundary {
    +doFilter(request, response, chain)
  }
  class ProblemHandler
  class ProblemStamp {
    <<ResponseBodyAdvice>>
    +beforeBodyWrite(body, ...)
  }
  ProblemStamp ..> RequestBoundary : leaves the refusal's code on the request
  ProblemHandler ..> RequestBoundary : leaves an unexpected failure on the request
  class PersonalDataMask {
    <<object>>
    +mask(text String) String
  }
  class LogMasking {
    <<StructuredLoggingJsonMembersCustomizer>>
    +customize(members)
  }
  class SentryMasking {
    <<BeforeSendCallback>>
    +execute(event, hint) SentryEvent
  }
  LogMasking ..> PersonalDataMask
  SentryMasking ..> PersonalDataMask
  class OutsideCalls {
    +record(call)
  }
  class OutsideCall {
    +String service
    +String operation
    +Outcome outcome
    +Int? status
    +Duration duration
    +String? externalId
  }
  OutsideCalls ..> OutsideCall
  class CallFilter
  class UseCaseObservations
  class Listening
  class Jobs
  RequestBoundary ..> LogContext : opens the request's scope
  CallFilter ..> LogContext : actor
  UseCaseObservations ..> LogContext : use_case, account_id
  Dispatcher ..> LogContext : command_id
  Listening ..> LogContext : actor, listener, caused_by
  Jobs ..> LogContext : actor, job
```

- `LogField` holds each context field's name in one place, such as `USE_CASE` with key `use_case`.
- `LogContext.with` puts its fields in the MDC, runs the block, and puts the MDC back as it found
  it, so a nested scope can't leave anything behind. `put` adds a field for the rest of the current
  scope; `CallFilter` uses it for the actor, the dispatcher for the command id once it has one, and
  the invite once it has found its account. An actor is written as `person:<id>`, `agent:<connection id>`,
  `admin`, `system` or `anonymous`. `ToolCalls` puts the tool's name as `tool` on a call to `/mcp`, and
  stamps a refusal's problem, so the line carries its `code` though the status is 200.
- `RequestBoundary` runs before Spring Security, right after the trace id is set, and wraps the
  whole request, every request, in a `LogContext` scope, so nothing put in the MDC outlives it.
  - It writes the request's line once the response is done: the route from Spring's matched
    pattern (none when nothing matched, Spring's `/**` included), the status, and the code that
    `Problems.stamp` leaves as a request attribute. It writes no line for the health and metrics
    addresses (`Machinery`).
  - It's the one place a request's unexpected failure is logged: the one `ProblemHandler` left on the
    request, or one that escaped a filter, which it answers itself with a stamped 500, unless the
    response is already committed.
- A line's optional field is added with `withField`, which leaves it out when it's null.
- `PersonalDataMask` holds the one matching rule, for emails and phone numbers, that `LogMasking`
  and `SentryMasking` both use. Spring Boot makes `LogMasking` itself, from
  `logging.structured.json.customizer`, so the rule is an object, not a bean.
- `SentryMasking` masks an event's message and its parameters, its exceptions' values and its
  breadcrumbs; it drops its request, user and transaction name, and the `http` breadcrumbs Sentry's
  servlet filter adds, since each can carry the path.
- `OutsideCalls.record` writes the outside-call line, so every adapter's line has the same fields,
  and times the call as `lume.outside.call`. The adapter decides the `outcome`: `done` when the
  service answered as expected, a 404 it asked about included; `failed` otherwise. A `done` line is
  INFO and a `failed` one WARN; the failure is thrown on, and whoever ran the work writes its ERROR.
  The Resend, SMTP and R2 adapters call it.
