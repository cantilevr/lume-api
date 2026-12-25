# The MCP server

How a customer's own agent calls lume: the MCP server at `/mcp`, and the tools each module adds to it.
Who may call it, and how an agent connects, is `identity`'s (see `modules/identity/security.md`); how
a module writes its tools is in `patterns/agents.md`.

It's built on the MCP Java SDK (`mcp-core`, with `mcp-json-jackson3`) and its transports for Spring
WebMvc (`org.springframework.ai:mcp-spring-webmvc`), without Spring AI's starter. It speaks two eras of
the protocol, since the clients agents use today don't all speak the newest yet:

- The 2026-07-28 revision, through the SDK's server for it (`io.modelcontextprotocol.modern`):
  stateless, with no `initialize`, no protocol session and no `Mcp-Session-Id`; each request a POST
  that stands alone, carrying its version in `_meta` and its method in the `Mcp-Method` header.
- The earlier revisions, up to 2025-11-25, through the SDK's legacy stateless server: the client
  opens with `initialize`, which the server answers with the client's version, or its own newest,
  and keeps nothing after it; each later request also stands alone.

Either way nothing about a call outlives it and any replica can answer it. Both servers take their
tools from one `ToolRegistry` and run them through one `ToolCalls`, so a module writes a tool once.

```mermaid
classDiagram
  class McpConfig {
    <<configuration>>
    +mcpServer(registry, schemas, calls, json) the 2026-07-28 server
    +mcpRoutes(server, registry, schemas, calls, json) the routes at /mcp, and the earlier revisions' server
  }
  class ToolDefinition {
    <<abstract>>
    +String name
    +String title
    +String description
    +KClass input
    +KType output
    +KClass sends
    +ToolHints hints
    #run(input I)* Any
    +call(input) Any
  }
  class ToolHints {
    +Boolean readOnly
    +Boolean destructive
    +Boolean idempotent
  }
  class NoInput {
    <<object>>
  }
  class NoOutput {
    <<object>>
  }
  class ToolRegistry {
    <<component>>
    +List~ToolDefinition~ tools
    +find(name) ToolDefinition?
    +listFor(account) List~ToolDefinition~
  }
  class ToolSchemas {
    <<component>>
    +inputOf(definition) JSON Schema
    +outputOf(definition) JSON Schema?
  }
  class ToolCalls {
    <<component>>
    +call(name, arguments) ToolResult
  }
  class ToolResult {
    <<sealed>>
    Answered(structured)
    Refused(problem)
  }
  ToolDefinition --> ToolHints
  ToolRegistry --> "*" ToolDefinition : every module's
  ToolRegistry ..> UseCaseRoutes : each tool's permission
  ToolRegistry ..> PermissionCatalogue : open to agents
  ToolRegistry ..> ProductGate : the account's products, for the list
  McpConfig ..> ToolRegistry : lists the tools
  McpConfig ..> ToolSchemas : their schemas
  McpConfig ..> ToolCalls : runs a call
  ToolCalls ..> ToolRegistry
  ToolCalls ..> CurrentCall : binds a fresh command id
  ToolCalls ..> Problems : a refusal's problem
  ToolCalls ..> ToolResult
  ToolSchemas ..> ToolDefinition : refuses to start without one's schemas
```

## The endpoint

- `McpConfig` builds both servers, each named `lume`, with the API's version (the OpenAPI spec's,
  `OpenApiConfig.VERSION`), offering tools only: no resources, prompts or sampling. `mcpRoutes` sends
  a `POST /mcp` carrying `Mcp-Method` to the 2026-07-28 server, and any other `POST /mcp` to the
  earlier revisions'; a `GET` or `DELETE` is answered 405 with `Allow: POST`, since neither opens a
  stream or keeps a session.
- The SDK's own checks that would answer before `ToolCalls` are off: its check of the arguments and
  the output against the tools' schemas, since `ToolCalls` reads the arguments as an endpoint reads a
  body, with the API's codes; and its `Origin` check, since the agents' chain owns CORS.
- Both servers run a call on the request's own thread: the 2026-07-28 transport does by itself, and
  the earlier revisions' server is built with `immediateExecution`. Run elsewhere, `CurrentCall` and
  the request's log context wouldn't be bound, and every list and call would fail.
- `/mcp` is on `identity`'s agents chain (see `modules/identity/security.md`): only an `AgentActor`
  reaches it. A request without a working access token is refused there, with a 401 and
  `WWW-Authenticate: Bearer resource_metadata="<issuer>/.well-known/oauth-protected-resource/mcp"`,
  so the client finds where to connect. A session, as a cookie or a session's Bearer, opens nothing
  on `/mcp`. `ToolCalls` checks again that the call's actor is an `AgentActor` and fails loudly
  otherwise, since the chain should never let one through.
- `CallFilter` binds `CurrentCall` with the agent, as for any request, and `LimitFilter` counts the
  request against the agents' limit before the transport reads it (see `limits/limits.md`). One HTTP
  request is one JSON-RPC message, so one tool call is one request, counted once.
- `RequestBoundary` writes the request's line as for any other, with the route `/mcp`; `ToolCalls`
  puts the tool's name in the log context as `tool` (`LogField.TOOL`), so the line says which, and
  stamps a refusal's problem as `ProblemStamp` does an endpoint's, so the line carries its `code`
  though the HTTP status is 200.

## The tools

- Each tool is its own bean, `<UseCase>Tool` in its module's `adapter/mcp/`, extending
  `ToolDefinition`. `ToolRegistry` collects every one at startup.
- A `ToolDefinition` names the tool, says what it does in a title and a description written for the
  agent, gives the types of its input and output, the command or query type it `sends`, and its
  hints, all to its constructor; the tool overrides `run`, which builds the command or query and
  sends it through the `Dispatcher`, as a controller's method does. `call` casts the input read by
  `ToolCalls` to the tool's type and runs it. Each tool sends exactly one command or query. Its
  input is a class, which `ToolCalls` reads the arguments into; its output a full type,
  `typeOf<PageResponse<WineResponse>>()`, since a response may be generic, and a page's schema is
  written from its items' type.
- `ToolRegistry` refuses to start when:
  - two tools share a name, or a name isn't lowercase words joined by `_` starting with its module's
    key (a hyphen in the key becomes `_`): `cellar_add_wine`;
  - a tool's `sends` has no use case, or its use case's permission (`UseCaseRoutes.permissionOf`)
    isn't in `PermissionCatalogue.openToAgents`, so a tool is never offered for something an agent
    can't do;
  - a read-only tool sends a command, or a tool that isn't read-only sends a query.
- `tools/list` answers the tools for the agent's account, sorted by name, read on each request: every
  base module's tools, such as `account`'s, always, and a product's only while the account has that
  product on, asked of `ProductGate`. So the list differs between accounts, and changes when a product
  is turned on or off. On the 2026-07-28 revision it carries the specification's caching hints for
  that: `cacheScope` private, since it's the caller's own, and a `ttlMs` of 5 minutes, so a client
  that keeps it sees a product's change within that; the earlier revisions have no such hints. The
  earlier revisions' server holds every tool and hides those `listFor` leaves out, asking `listFor`
  once per request. `listFor` asks `ProductGate` once per product, whatever its number of tools. A call to a tool of a product that's off, from a list kept from before, still
  reaches the dispatcher, whose product check refuses it with `product.off`, as a tool error. The list
  isn't narrowed by the agent's permissions: a tool the person's role doesn't grant is listed, and
  calling it is refused with `access.denied`. Each entry has the tool's name, title,
  description, input and output schemas, and its hints as MCP's annotations: `readOnlyHint`,
  `destructiveHint`, `idempotentHint`, and `openWorldHint` false, since a tool touches only lume.
- A destructive tool, one that removes something, has `destructive` set, so the agent asks its person
  before calling it. A tool's description says what a repeat does (see `patterns/agents.md`).

## Schemas

- Each tool's input and output are JSON Schema, generated the way the OpenAPI spec is: by springdoc,
  in a test, and committed. Production only reads them, since springdoc's configuration is off there
  (see `web/openapi.md`).
- `mcp-tools.json`, at the repository's root beside `openapi.json`, holds every tool's, by name,
  sorted: its `input` and its `output`. The build copies it into the jar. `ToolSchemas` reads every
  `mcp-tools.json` on the classpath at startup, refusing to start when two hold the same tool, and
  `McpConfig` gives each tool its schemas from them, on both revisions. `ToolSchemas` also refuses to
  start when a tool the files don't hold is registered, naming the tools and saying to run
  `./gradlew integrationTest -PwriteMcpTools`; so an image built without the file never starts, and CI's
  `image` job, which starts it, fails. Only while `-PwriteMcpTools` writes them (`lume.tools.write`)
  is such a tool given a bare object, `{"type": "object"}`, and no output schema, so
  `ToolSchemasTest` can start the app and write it.
- `ToolSchemasTest` generates them with springdoc on: each type through springdoc's `ModelConverters`,
  with the API's own (`ChangeSchemas`, `MoneySchemas`, `TranslatedTextSchemas`, `PageSchemas`),
  springdoc's Kotlin handling, and `ValueSchemas.writeListsAsRefs`, as for the spec; the components
  they refer to, such as each `ValueSchema`, from the spec springdoc generates. So a tool's limits
  and codes are the endpoint's: a name over its length is refused with the same code either way, and
  an agent reads the same `maxLength` a Console form does.
- MCP wants each schema whole, an `object` at its root, so every component a schema refers to is
  copied into its own `$defs`, and its `$ref`s point there. A tool with no input takes `NoInput`, an
  object with no properties (`@Schema(types = ["object"])`, since a `data object` has none for swagger
  to read); one that answers nothing, as an endpoint answering 204, answers `NoOutput`, the same,
  written as `{}`.
- `ToolSchemasTest` fails when the committed file differs from what the code generates;
  `./gradlew integrationTest -PwriteMcpTools` writes it over. It also checks every tool's input and output: an
  `object` at the root, every `$ref` resolved inside it, and, for a tool whose input is a
  controller's request type, or whose output a response type named as a component in the spec (a
  page's isn't, since the spec names it after its items), the same properties and rules as that
  request or response in the spec springdoc generates (which `OpenApiTest` holds equal to
  `openapi.json`).
- The fixtures' tools (`TestTools`) have their own file, `src/test/resources/mcp-tools.json`,
  written by the same test, so the endpoint's tests list them with their schemas.
- Tools aren't in the OpenAPI spec, and the clients know nothing of them.

## A call

```mermaid
sequenceDiagram
  autonumber
  participant A as Agent
  participant Sec as identity's agents chain
  participant CF as CallFilter
  participant LF as LimitFilter
  participant T as The SDK's transport
  participant TC as ToolCalls
  participant Def as The module's tool
  participant D as Dispatcher
  A->>Sec: POST /mcp, tools/call, with Bearer lume_at_...
  Sec->>Sec: the token to an AgentActor, else 401 with WWW-Authenticate
  Sec->>CF: the AgentActor
  CF->>LF: CurrentCall bound
  LF->>LF: count against the account's agents limit
  alt over the limit
    LF-->>A: 429, request.too_many, with Retry-After
  end
  LF->>T: the request
  alt no such tool
    T-->>A: a JSON-RPC error, as the SDK answers an unknown tool
  end
  T->>TC: call(name, arguments)
  TC->>TC: read the arguments as the tool's input type
  alt they don't read
    TC-->>A: a tool error, request.malformed, each field at fault
  end
  TC->>TC: bind CurrentCall again, with a fresh UUIDv7 as its command id
  TC->>Def: call(input)
  Def->>D: send(command) or ask(query), built with Fields
  alt refused
    D-->>TC: a Refusal
    TC-->>A: a tool error, isError true, the problem as structured content
  end
  D-->>Def: the result
  Def-->>TC: the response, as the controller answers it
  TC-->>A: the response as structured content, and as JSON text
```

- `ToolCalls` reads the arguments with the API's `ObjectMapper`, as a request body is read, so a
  field of the wrong type is `request.field.malformed` and one the API doesn't know
  `request.field.unknown`, on the field's path, as for an endpoint.
- A tool call is always given a fresh command id, a UUIDv7, so the dispatcher's rule that a command
  in an account carries one holds without asking the agent for a key. Nothing replays a tool call: a
  tool is safe to repeat by what it does, never by its id (see `patterns/commands.md`, Idempotency).
- A refusal is an answer the agent reads and acts on, not a protocol failure: the tool result has
  `isError: true`, its structured content is the problem details the endpoint would answer (`status`,
  `code`, `params`, and `errors` when there are fields), and its text content the same, as JSON, for
  a client that shows only text. `TryLater` keeps its `retryAfter` in `params`.
- An answer is the endpoint's response, written by the same `ObjectMapper`, as structured content,
  and again as JSON text.
- Any other failure is logged once by `ToolCalls`, as `RequestBoundary` logs a request's, and
  answered as a tool error `server.error` with the request's `traceId`, with no detail.
- A use case's metrics and trace are the dispatcher's, as for any call (see `observability/`).

## Testing

- `McpTest`, in `platform.testing`, beside `WebTest`, starts the context with its HTTP layer and
  calls `/mcp` as an agent, on the 2026-07-28 revision: `callTool(name, arguments, token)` sends the
  call with the token, a `String`, as `Authorization: Bearer`, and answers the tool's result,
  structured, or its problem, as a `ToolResult`; `listTools(token)` answers `tools/list`'s result;
  `send(method, params, credentials, name)` sends any request with the headers and `_meta` the
  revision asks for, for a test that reads the answer itself; `committed(tool, part)` answers a
  tool's `input` or `output` schema as the `mcp-tools.json` files on the classpath hold it.
  `platform.testing` imports nothing of `identity`: a module's test gets the token from `identity`'s
  `aConnection(...)`, as its `TestAgent.access` (see `modules/identity/testing.md`).
- Each module's tools are tested through `McpTest`: one test per tool that it answers what its
  endpoint answers, and one that a refusal arrives as a tool error with the endpoint's code. The use
  case's own tests stay where they are.
- `ToolRegistryTest` checks each reason the registry refuses to start, and `listFor`, with a
  `ProductGate` of its own. `ToolSchemasStartupTest` checks that `ToolSchemas` refuses a tool no file
  holds, and takes it while the files are written.
- The server's own tests, `McpEndpointTest`, sit beside `AgentChainTest` in `identity`, since they
  need a real agent's token: on both revisions, the list, each tool's committed schemas, an answer,
  a refusal and an unknown tool; on 2026-07-28, since the two share `ToolCalls`, also a fresh
  command id, arguments that don't read, a failure, a `TryLater`, and the request's line; and that
  any origin may call. They call the fixture tools `TestTools` imports, in the test module, that
  send `TestUseCases`' commands, so they import `identity`'s `DeclaredTestPermissions`, which opens
  those commands' permissions to agents.
