# Metrics

What the API measures, and how Grafana Cloud gets it: Alloy reads the API's Prometheus address every
60 seconds.

## Addresses

| Address | Port | Reachable from | Shows |
|---|---|---|---|
| `/health` | The API's public port, 8080 | Anyone, through the load balancer | `UP` or `DOWN` only. It checks the database, waiting at most the pool's 5-second connection timeout |
| `/actuator/prometheus` | The management port, 8081 | Inside the cluster only. The load balancer never routes to it | Every metric. Actuator exposes nothing else but health |
| `/actuator/health/liveness`, `/actuator/health/readiness` | The management port, 8081 | The cluster's probes | Liveness: the app is running. Readiness: it can reach the database and has migrated |

## Names and tags

- Names are Micrometer's: lowercase, dot-separated, with underscores inside a word. Ours start with
  `lume.`, such as `lume.use_case`. Prometheus shows them with underscores: `lume_use_case_seconds`.
- Tags are snake_case, named as the log fields are (see `logging.md`), so a metric's tag finds its
  lines: `use_case="identity:invites:issue"`.

## What is measured

A metric exists only if an alert needs it, or it answers "is it slow, and where?".

From Spring, as they come:

| Metric | Shows |
|---|---|
| `http.server.requests` | Each route's count, timing and status |
| JVM memory, GC and threads; process CPU | Whether the API itself is struggling |
| HikariCP | The connection pool: in use, waiting, timeouts |
| `logback.events` | Lines written at each level |

Our own:

| Metric | Kind | Tags | Made by |
|---|---|---|---|
| `lume.use_case` | Timer | `use_case`, `outcome`: done, refused, failed | The dispatcher's observation (see `tracing.md`) |
| `lume.event.delivery` | Timer | `listener`, `event`, `outcome`: handled, skipped, failed | `Listening` |
| `lume.event.stuck` | Gauge | `listener` | Events that have failed 10 times or more, counted from the registry |
| `lume.job.run` | Timer | `job`, `outcome`: done, failed | `Jobs` |
| `lume.job.last_success` | Gauge | `job` | `Jobs`: when each job last succeeded |
| `lume.job.interval` | Gauge | `job` | `Jobs`: the longest gap between a job's runs, from its schedule |
| `lume.outside.call` | Timer | `service`, `operation`, `outcome`: done, failed | `OutsideCalls`, beside its line |
| `lume.limit.refused` | Counter | `rule`: people, agents, anonymous, client-registrations, agent-refreshes | `LimitFilter`, and Register an agent client and Refresh an agent's tokens for their own rules: each call refused over a limit. Never the key, which would make a series per person, account or address |

Not measured: business figures, such as sign-ins or accounts created.

## Series

Grafana Cloud's free tier holds 10,000 series. To stay well under it:

- Tags take values only from closed sets: routes, use cases, outcomes, listeners, jobs, services.
  `MetricTagGuard`, a `MeterFilter` in `platform`, refuses any tag named like an id: ending in `_id`, `.id`, `-id` or `Id`. Which account or command was slow is for traces and logs, which carry the ids.
- No histograms: a timer shows its count, sum and max.

## What each alert reads

| Alert (see the System overview in `lume-backlog`) | Reads |
|---|---|
| API unreachable | Grafana's uptime check on `/health` |
| API keeps restarting | The pod's restarts, from the Kubernetes metrics |
| Node out of memory, out of disk | The node's metrics |
| A new error | Sentry |
| Errors rising | `http.server.requests`, status 5xx |
| An event can't be delivered | `lume.event.stuck` |
| A job failed | `lume.job.run`, outcome failed |
| A job stopped running | `lume.job.last_success`, the latest across pods (only the pod holding the lock moves it), older than twice `lume.job.interval` |
| Database getting full or busy | The database's metrics |
| A free tier running out | Grafana's and Sentry's own usage figures |
