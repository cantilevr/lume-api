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
    +String key
  }
  class LogContext {
    <<object>>
    +with(fields Map~LogField, Any~, block) T
    +put(field LogField, value Any)
  }
  LogContext ..> LogField
  class RequestLogFilter {
    +doFilter(request, response, chain)
  }
  class ProblemStamp {
    <<ResponseBodyAdvice>>
    +beforeBodyWrite(body, ...)
  }
  ProblemStamp ..> RequestLogFilter : leaves the refusal's code on the request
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
    +record(service, operation, status, duration, externalId)
  }
  class CallFilter
  class UseCaseObservations
  class Listening
  class Jobs
  RequestLogFilter ..> LogContext : opens the request's scope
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
  the invite once it has found its account. An actor is written as `person:<id>`, `admin`, `system`
  or `anonymous`.
- `RequestLogFilter` runs before Spring Security, right after the trace id is set, so a request
  refused by security or by `CallFilter` still has its line. It opens a `LogContext` scope around the
  request and writes the line once the response is done: the route from Spring's matched pattern,
  the status, and the refusal's code, which `Problems.stamp` leaves as a request attribute. It skips
  the health and metrics addresses (`Machinery`).
- A line's optional field is added with `withField`, which leaves it out when it's null.
- `PersonalDataMask` holds the one matching rule, for emails and phone numbers, that `LogMasking`
  and `SentryMasking` both use. Spring Boot makes `LogMasking` itself, from
  `logging.structured.json.customizer`, so the rule is an object, not a bean.
- `SentryMasking` masks an event's message and its parameters, its exceptions' values and its
  breadcrumbs, and drops its request and user.
- `OutsideCalls.record` writes the outside-call line, so every adapter's line has the same fields.
  The Resend and R2 adapters call it; it comes with the first of them.
