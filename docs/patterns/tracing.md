# Tracing

How one request's work is followed through the API: spans, sent through Alloy to Grafana Cloud, and
the trace id every log line carries (see `logging.md`).


- Every request is traced (sampling 1.0), through Micrometer Tracing and OpenTelemetry. Spans go to
  Alloy, which sends them to Grafana Cloud. Health checks and metrics collection aren't traced.
  Until Alloy runs (LUME-77), no endpoint is set and spans go nowhere.
- The spans: the request; each use case, made by the dispatcher through Micrometer's Observation
  API and named after its use case; each SQL statement, without its parameters' values; each
  outgoing HTTP call. Spring Security's and the scheduler's own observations are off, so neither
  adds spans of its own.
- An incoming `traceparent` is ignored: the API starts its own trace. The response returns the
  trace id in `Lume-Trace-Id`, which clients show when something goes wrong. A 5xx's problem body
  carries it too, as `traceId`, the reference Console shows.
- An event's header carries the publishing span's `traceparent`, so a listener's span continues
  the request's trace, even on a retry. A job run starts its own trace.

```mermaid
flowchart LR
  req[Request<br/>identity:invites:issue] --> cmd[Use case span<br/>command_id]
  cmd --> sql[SQL spans]
  cmd -->|event, with traceparent| lis[Listener<br/>caused_by = command_id]
  lis --> resend[Resend call<br/>external_id]
```
