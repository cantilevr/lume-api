# Tracing

```mermaid
classDiagram
  class TraceIdFilter {
    +doFilter(request, response, chain)
  }
  class Dispatcher
  class Jobs
  class EventPublisher
  class Listening
  Dispatcher ..> ObservationRegistry : one observation per use case
  Jobs ..> ObservationRegistry : a new trace per run
  EventPublisher ..> Tracer : writes the header's traceparent
  Listening ..> Tracer : continues the trace from it
```

- `TraceIdFilter` adds `Lume-Trace-Id` to every response. Ignoring an incoming `traceparent` is
  configuration (Micrometer's propagation settings), not a class.
- The dispatcher wraps each use case in a Micrometer observation named after it, which makes both
  the use case's span and its timing metric.
- `Jobs` starts each run in an observation of its own, so a run is a trace of its own.
- `EventPublisher.header()` writes the current span's `traceparent` into the header. `Listening`
  starts the listener's span as its child, so the listener continues the request's trace, even on a
  retry.
