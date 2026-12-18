# platform

The machinery every use case runs in, one sub-package per concern. It holds no product's rules and
depends only on `shared`; where it needs a module's answer, it declares an interface that module
implements. Drawn as Foundation builds it.

| Sub-package | Part | Holds |
|---|---|---|
| `command` | [Use cases and the dispatcher](command/dispatcher.md) | Commands, queries, use cases, `CommandId`, the dispatcher |
| `command` | [The command log and transactions](command/command-log.md) | Claims, the log, and how each transaction is set up |
| `security` | [Actors, permissions and the current call](security/actors.md) | The actors, `CurrentCall`, `Permission`, and the permission and product gates |
| `limits` | [Rate limits](limits/limits.md) | `RateLimits`, `LimitRule`, `LimitFilter`: how many calls each caller may make |
| `mcp` | [The MCP server](mcp/mcp.md) | The `/mcp` endpoint, `ToolDeclarations`, `ToolDefinition`, `ToolRegistry`, `ToolCalls`, `ToolSchemas` |
| `event` | [Events](event/events.md) | Event types, the header, publishing, listening and retries |
| `error` | [Errors](error/errors.md) | Refusals, error codes, `Fields`, problem details |
| `web` | [JSON](web/json.md) | How requests and responses are read and written |
| `web` | [The OpenAPI spec](web/openapi.md) | How the spec is generated, and each endpoint's refusal codes |
| `web` | [Paging](web/paging.md) | `PageRequest`, `Cursor`, `Page`, `PageResponse`, `PageSchemas` |
| `web` | [Changes](web/changes.md) | `Change`, for partial updates |
| `persistence` | [Persistence](persistence/persistence.md) | The command log, event registry and job lock tables |
| `persistence` | [Paging](web/paging.md) | `Keyset`, a list's order and its keyset condition |
| `files` | [Files](files/files.md) | `FileStore`, `FileKey`, file types, rules and keys, `FileIntake`, and `UploadResponse`, in `web` |
| `live` | [Streams](live/streams.md) | `Streams`, and how account events reach them |
| `jobs` | [Jobs and the clock](jobs/jobs.md) | Jobs, `AccountDirectory`, the clock, and Foundation's jobs |
| `observability` | [Logging](observability/logging.md) | The log context, the request line, masking, outside calls |
| `observability` | [Tracing](observability/tracing.md) | The trace id header, observations, and traces through events |
| `observability` | [Metrics](observability/metrics.md) | The tag guard, and the meters `platform` registers |
| `testing` | [Test fixtures](testing/testing.md) | The test database, the bases for use case and web tests, the test clock, the fake file store, the test module |
