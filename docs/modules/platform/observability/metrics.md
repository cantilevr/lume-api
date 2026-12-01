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
  class UseCaseObservations
  EventMetrics ..> MeterRegistry : registers lume.event.stuck
  Jobs ..> MeterRegistry : lume.job.run, lume.job.last_success
  Listening ..> MeterRegistry : lume.event.delivery
  OutsideCalls ..> MeterRegistry : lume.outside.call
  UseCaseObservations ..> ObservationRegistry : lume.use_case
```

- `MetricTagGuard` fails at startup when any meter declares a tag ending in `_id`, so the mistake
  never reaches production.
- `EventMetrics` counts, per listener, the registry's events that have failed 10 times or more, with
  one query each time Alloy reads the address.
- `Jobs` keeps each job's last success in memory, in epoch seconds, set to the API's start time when
  it starts. A restart therefore never looks like a stopped job. It finds the jobs at startup from
  every `@SchedulerLock` method in the context, so a job that hasn't run yet still has its gauge.
- `lume.job.run` is tagged `done` when the body returns and `failed` when it throws; the failure is
  rethrown. Only the pod holding the lock runs the body, so only its gauge moves: an alert reads the
  latest across pods.
