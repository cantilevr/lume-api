# Tracing

```mermaid
classDiagram
  class TraceIdFilter {
    +doFilter(request, response, chain)
  }
  class ObservabilityConfig {
    +untracedAddresses() ObservationPredicate
  }
  class UseCaseObservations {
    +around(useCase, account, work) R
  }
  class Dispatcher
  class Jobs
  class EventPublisher
  class Listening
  Dispatcher ..> UseCaseObservations : around each use case
  UseCaseObservations ..> ObservationRegistry : one observation per use case
  Jobs ..> Tracer : a span with no parent per run
  EventPublisher ..> Tracer : writes the header's traceparent
  Listening ..> Tracer : continues the trace from it
```

- `TraceIdFilter` runs right after Spring's own request observation filter, before anything else
  can answer: it adds `Lume-Trace-Id` to every response, and leaves the trace id as a request
  attribute for `Problems.stamp`. Ignoring an incoming `traceparent` is configuration
  (`management.tracing.propagation.consume` is empty), not a class.
- `ObservabilityConfig`'s predicate drops the observation of a request to the health or metrics
  addresses, so they're neither traced nor timed. Spring Security's observations (`spring.security`)
  and the scheduler's (`tasks.scheduled`) are turned off in configuration: they'd add spans per
  request, and a trace per scheduler tick on every pod.
- Each SQL statement is a span, made by datasource-micrometer's proxy around the `DataSource`, for
  statements only (`jdbc.includes: QUERY`), and without parameter values, its default.
- `UseCaseObservations` wraps each use case in a Micrometer observation, `lume.use_case`, named
  after it, which makes both the use case's span and its timing metric (tagged with its outcome, see
  `metrics.md`), and puts its `use_case` and `account_id` in the log context.
- `Jobs` starts each run in a span of its own, with no parent, straight from the `Tracer`, so a run
  is a trace of its own. Not an observation, which would add a second timer beside `lume.job.run`.
- `EventPublisher.header()` writes the current span's `traceparent` into the header. `Listening`
  starts the listener's span as its child, so the listener continues the request's trace, even on a
  retry.
