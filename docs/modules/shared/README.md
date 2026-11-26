# shared

What every module uses and no module owns: ids and values, actors, the use case machinery, events,
errors, files, jobs and the clock, logging, tracing and metrics. It depends on no module; where it
needs a module's answer, it declares an interface that module implements. Drawn as Foundation
builds it.

| Part | Holds |
|---|---|
| [Ids and values](ids-and-values.md) | The ids, `Email`, `Language`, `Module`, `FileKey` |
| [Actors and the current call](actors.md) | The four actors, and `CurrentCall` |
| [Use cases and the dispatcher](dispatcher.md) | Commands, queries, use cases, the dispatcher and its gates |
| [The command log and transactions](command-log.md) | Claims, the log, and how each transaction is set up |
| [Events](events.md) | Event types, the header, publishing, listening and retries |
| [Paging](paging.md) | `PageRequest`, `Cursor`, `Page` |
| [Changes](changes.md) | `Change`, for partial updates |
| [JSON](json.md) | How requests and responses are read and written |
| [The OpenAPI spec](openapi.md) | How the spec is generated, and each endpoint's refusal codes |
| [Persistence](persistence.md) | The command log, event registry and job lock tables |
| [Errors](errors.md) | Refusals, error codes, `Fields`, problem details |
| [Files](files.md) | `FileStore`, file types, rules and keys |
| [Jobs and the clock](jobs.md) | Jobs, `AccountDirectory`, the clock, and Foundation's jobs |
| [Logging](logging.md) | The log context, the request line, masking, outside calls |
| [Tracing](tracing.md) | The trace id header, observations, and traces through events |
| [Metrics](metrics.md) | The tag guard, and the meters `shared` registers |
| [Test fixtures](testing.md) | The test database, the bases for use case and web tests, the test clock, the fake file store, the test module |
