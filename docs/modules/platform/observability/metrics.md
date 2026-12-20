# Metrics

```mermaid
classDiagram
  class MetricTagGuard {
    <<MeterFilter>>
    +map(id) Id
  }
  class EventMetrics {
    +stuck(listener) Long
  }
  class Jobs {
    <<aspect>>
    +run(call, lock)
  }
  class Listening
  class OutsideCalls
  class LimitFilter
  class UseCaseObservations {
    +around(useCase, account, work) R
  }
  class ObservabilityConfig {
    +useCaseWithoutErrorTag() MeterFilter
  }
  EventMetrics ..> MeterRegistry : registers lume.event.stuck
  Jobs ..> MeterRegistry : lume.job.run, lume.job.last_success, lume.job.interval
  Listening ..> MeterRegistry : lume.event.delivery
  OutsideCalls ..> MeterRegistry : lume.outside.call
  UseCaseObservations ..> ObservationRegistry : lume.use_case
  LimitFilter ..> MeterRegistry : lume.limit.refused
  RegisterClient ..> MeterRegistry : lume.limit.refused
  MetricTagGuard ..> MeterRegistry : filters every meter
  ObservabilityConfig ..> MeterRegistry : drops error from lume.use_case
```

- `MetricTagGuard` fails at startup when any meter declares a tag named like an id: ending in `_id`,
  `.id`, `-id` or `Id`, so the mistake never reaches production. A meter made on first use, such as a
  timer, fails that first use instead, which the tests reach. Should one slip past them, the call that
  made the meter fails: a use case answers 500 even after its command committed, and its span is never
  ended, since the metrics handler throws before the tracing handler stops.
- `UseCaseObservations` tags `lume.use_case` with `outcome`: `done` when the use case returns,
  `refused` when it throws a `Refusal`, `failed` when it throws anything else. Both throws still mark
  the span as an error.
- Micrometer adds an `error` tag, the exception's class name, to every observation's timer.
  `ObservabilityConfig`'s `useCaseWithoutErrorTag` removes it from `lume.use_case`: `outcome` says
  the same, and each exception class would add series.
- `/actuator/prometheus` and the health endpoints are the only Actuator endpoints exposed, on the
  management port. Readiness checks `readinessState` and `db`; Flyway migrates before the app is
  ready, and a failed migration stops it.
- `EventMetrics` registers `lume.event.stuck` at startup for every `@Listener` in the context, so a
  listener with nothing stuck still has its series. Each gauge counts its listener's undelivered
  events that have failed 10 times or more, with one query each time Alloy reads the address.
- `Listening` tags `lume.event.delivery` with `outcome`: `handled` when the listener returns,
  `skipped` when its command is refused (see `event/events.md`), `failed` when it throws.
- `Jobs` keeps each job's last success in memory, in epoch seconds, set to the API's start time when
  it starts. A restart therefore never looks like a stopped job. It finds the jobs at startup from
  every `@SchedulerLock` method in the context, so a job that hasn't run yet still has its gauge.
- `lume.job.run` is tagged `done` when the body returns and `failed` when it throws; the failure is
  rethrown. Only the pod holding the lock runs the body, so only its gauge moves: an alert reads the
  latest across pods.
- `Jobs` registers `lume.job.interval` at startup for every job with a schedule, in seconds, from
  `JobInterval`. For crons, it is the longest gap between their runs from now until each has run past 8
  days ahead, in each cron's `zone` (the JVM's when it has none): an uneven or weekly schedule shows its
  longest gap, and several crons on one method, or one lock name on several methods, are merged into one
  list of runs first. A `fixedRate` or `fixedDelay`, read as Spring reads it (`5m`, `PT5M`, or a number
  in its `timeUnit`), gives its duration; beside other schedules, the shortest fixed one wins, as no gap
  can be longer. Settings (`${...}`) are read first, as `retry-events`' `lume.events.retry-cron` is. A
  job that is off (`"-"`), or a lock with no schedule, has no interval, so no alert reads it as stopped.
  Every daily job sets `zone = "UTC"`, so a clock change never shows as a 23 or 25-hour gap.
- `LimitFilter` counts `lume.limit.refused` on each call it refuses, tagged with its rule's `rule`:
  `people`, `agents` or `anonymous`; `identity`'s Register a client counts its own,
  `client-registrations` (see `limits/limits.md`). A rule's tag is its name in lower kebab case
  (`LimitRule.tag`).
