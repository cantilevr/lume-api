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
    +run(name, block)
  }
  class Listening
  class OutsideCalls
  class Dispatcher
  EventMetrics ..> MeterRegistry : registers lume.event.stuck
  Jobs ..> MeterRegistry : lume.job.run, lume.job.last_success
  Listening ..> MeterRegistry : lume.event.delivery
  OutsideCalls ..> MeterRegistry : lume.outside.call
  Dispatcher ..> ObservationRegistry : lume.use_case
```

- `MetricTagGuard` fails at startup when any meter declares a tag ending in `_id`, so the mistake
  never reaches production.
- `EventMetrics` counts, per listener, the registry's events that have failed 10 times or more, with
  one query each time Alloy reads the address.
- `Jobs` keeps each job's last success in memory, set to the API's start time when it starts. A
  restart therefore never looks like a stopped job.
