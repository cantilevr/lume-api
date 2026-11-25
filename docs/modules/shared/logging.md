# Logging and tracing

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
    +String key
  }
  class LogContext {
    +with(fields Map~LogField, Any~, block) T
    +put(field LogField, value Any)
  }
  LogContext ..> LogField
  class RequestLogFilter {
    +doFilter(request, response, chain)
  }
  class TraceIdFilter {
    +doFilter(request, response, chain)
  }
  class ProblemHandler
  ProblemHandler ..> RequestLogFilter : leaves the refusal's code on the request
  class PersonalDataMask {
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
    +record(service, operation, status, duration, externalId)
  }
  class CallFilter
  class Dispatcher
  class Listening
  class Jobs
  class EventPublisher
  CallFilter ..> LogContext : actor
  Dispatcher ..> LogContext : useCase, commandId, accountId
  Listening ..> LogContext : actor, listener, causedBy
  Jobs ..> LogContext : actor, job
  Dispatcher ..> ObservationRegistry : one observation per use case
  Jobs ..> ObservationRegistry : a new trace per run
  EventPublisher ..> Tracer : writes the header's traceparent
  Listening ..> Tracer : continues the trace from it
```

- `LogField` holds each context field's name in one place, such as `USE_CASE` with key `useCase`.
- `LogContext.with` puts its fields in the MDC, runs the block, and puts the MDC back as it found
  it, so a nested scope can't leave anything behind. `put` adds a field for the rest of the current
  scope; the invite uses it once it has found its account.
- `RequestLogFilter` runs after `CallFilter` and writes the request's line once the response is done:
  the route from Spring's matched pattern, the status, and the refusal's code, which `ProblemHandler`
  leaves as a request attribute. It skips the health and metrics addresses.
- `TraceIdFilter` adds `Lume-Trace-Id` to every response. Ignoring an incoming `traceparent` is
  configuration (Micrometer's propagation settings), not a class.
- `PersonalDataMask` holds the one matching rule, for emails and phone numbers, that `LogMasking`
  and `SentryMasking` both use.
- `OutsideCalls.record` writes the outside-call line, so every adapter's line has the same fields.
  The Resend and Spaces adapters call it.
- The dispatcher wraps each use case in a Micrometer observation named after it, which makes both
  the use case's span and its timing metric.
