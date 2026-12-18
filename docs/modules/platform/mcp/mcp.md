# The MCP server

How a customer's own agent calls lume: the MCP server at `/mcp`, and the tools each module adds to it.
Who may call it, and how an agent connects, is `identity`'s (see `modules/identity/security.md`); how
a module writes its tools is in `patterns/agents.md`.

It's built on the MCP Java SDK's stateless server, over its Streamable HTTP transport for Spring
WebMvc (the `mcp-spring-webmvc` artifact), without Spring AI's starter. Stateless, as the MCP
specification's 2026-07-28 revision has it: no protocol session, no `Mcp-Session-Id`, each request a
POST that stands alone, so nothing about a call outlives it and any replica can answer it. The SDK
negotiates the protocol's version with a client that still speaks an earlier one.

```mermaid
classDiagram
  class McpConfig {
    <<configuration>>
    +mcpServer(registry, calls) the SDK's stateless server
    +mcpRoutes(server) the routes at /mcp
  }
  class ToolDeclarations {
    <<interface>>
    +List~ToolDefinition~ tools
  }
  class ToolDefinition {
    +String name
    +String title
    +String description
    +KClass input
    +KClass output
    +KClass sends
    +ToolHints hints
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
  class ToolRegistry {
    <<component>>
    +List~ToolDefinition~ tools
    +find(name) ToolDefinition?
    +listFor(account) List~ToolDefinition~
  }
  class ToolSchemas {
    <<component>>
    +inputOf(definition) JSON Schema
    +outputOf(definition) JSON Schema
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
  ToolRegistry --> "*" ToolDeclarations : every module's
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
```

## The endpoint

- `McpConfig` builds the SDK's stateless server, named `lume`, with the API's version, offering tools
  only: no resources, prompts or sampling. Its transport answers `POST /mcp`; a `GET` or `DELETE` is
  answered 405, since a stateless server opens no stream and keeps no session.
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
  puts the tool's name in the log context as `tool` (`LogField.TOOL`), so the line says which.

## The tools

- Each module declares its tools in one bean, `<Module>Tools` in its `adapter/mcp/`, implementing
  `ToolDeclarations`. `ToolRegistry` collects every module's at startup.
- A `ToolDefinition` names the tool, says what it does in a title and a description written for the
  agent, gives the types of its input and output, the command or query type it `sends`, its hints,
  and the function that builds the command or query and sends it through the `Dispatcher`, as a
  controller's method does. Each tool sends exactly one command or query.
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
  is turned on or off. It carries the specification's caching hints for that: `cacheScope` private,
  since it's the caller's own, and a `ttlMs` of 5 minutes, so a client that keeps it sees a product's
  change within that. A call to a tool of a product that's off, from a list kept from before, still
  reaches the dispatcher, whose product check refuses it with `product.off`, as a tool error. The list
  isn't narrowed by the agent's permissions: a tool the person's role doesn't grant is listed, and
  calling it is refused with `access.denied`. Each entry has the tool's name, title,
  description, input and output schemas, and its hints as MCP's annotations: `readOnlyHint`,
  `destructiveHint`, `idempotentHint`, and `openWorldHint` false, since a tool touches only lume.
- A destructive tool, one that removes something, has `destructive` set, so the agent asks its person
  before calling it. A tool's description says what a repeat does (see `patterns/agents.md`).

## Schemas

- `ToolSchemas` writes each tool's input and output as JSON Schema from the same types and the same
  converters as the OpenAPI spec: springdoc's `ModelConverters` with the API's own (`ChangeSchemas`,
  `MoneySchemas`, `TranslatedTextSchemas`) and every `ValueSchema` bean (see `web/openapi.md`). So a
  tool's limits and codes are the endpoint's: a name over its length is refused with the same code
  either way, and an agent reads the same `maxLength` a Console form does.
- MCP wants each schema whole, an `object` at its root, so `ToolSchemas` copies every component a
  schema refers to into its own `$defs`, and points its `$ref`s there. A tool with no input takes
  `NoInput`, an object with no properties.
- `ToolSchemasTest` checks every tool's input schema: an `object` at the root, every `$ref` resolved
  inside it, and, for a tool whose input is a controller's request type, the same properties and
  rules as that request in `openapi.json`.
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
  T->>TC: call(name, arguments)
  alt no such tool
    TC-->>A: a JSON-RPC error, as the SDK answers an unknown tool
  end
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
  calls `/mcp` as an agent: `callTool(name, arguments, token)` sends the call with the token, a
  `String`, as `Authorization: Bearer`, and answers the tool's result, structured, or its problem.
  `platform.testing` imports nothing of `identity`: a module's test gets the token from `identity`'s
  `aConnection(...)`, as its `TestAgent.accessToken` (see `modules/identity/testing.md`).
- Each module's tools are tested through `McpTest`: one test per tool that it answers what its
  endpoint answers, and one that a refusal arrives as a tool error with the endpoint's code. The use
  case's own tests stay where they are.
