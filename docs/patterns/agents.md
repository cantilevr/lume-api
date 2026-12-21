# Agents

How a module lets a customer's own agent work in it: the permissions it opens to agents, and the
tools it adds to the MCP server. Who an agent is, and how it connects, is in `authentication.md`;
the server itself in `modules/platform/mcp/mcp.md`.

## What an agent may do

- An agent is the `AgentActor`: it acts as the person who connected it, in one account, holding only
  what that person's role grants among the permissions open to agents (see `permissions.md`, Agents).
- A module opens a permission in its permissions object's `agents`:

  ```kotlin
  object CellarPermissions : DeclaredPermissions {
      val WINES_LIST = Permission(Module.CELLAR, "wines", "list")
      // ...
      override val agents = setOf(WINES_LIST, WINES_VIEW, WINES_ADD, ...)
  }
  ```

- Open a permission only when an agent using it can't widen its own reach, act on the account's
  people, or take something no one could put back without a person. Each module's README lists what it
  opens, and `lume-backlog`'s product document says the same in words.

## A module's tools

- Each tool is its own bean, in its own file in the module's `adapter/mcp/`, named after the use
  case it sends: `<UseCase>Tool`, such as `GetAccountTool` or `AddWinesTool`. It extends
  `ToolDefinition`, passing its name, title, description, types and hints to the constructor, and
  overrides `run`. It sits beside the controllers and works as they do: it builds a command or query
  with `Fields` and sends it through the `Dispatcher`. It calls no service and no use case. Its
  tests spell its name out, as an endpoint's spell out its path.
- One tool per use case an agent needs, named `<module>_<verb>_<thing>`, the verb and thing as the use
  case says them: `cellar_add_wine`, `cellar_list_wines`, `account_get_account`. A tool sends exactly
  one command or query, named in its definition's `sends`, and its use case's permission must be open
  to agents, or the API doesn't start.
- Its input:
  - The account is never an argument: it's the agent's own, from the `AgentActor`.
  - When the endpoint takes nothing but the account in its path, the tool's input is the controller's
    request type itself, so its schema is the endpoint's body's.
  - When the endpoint also takes an id in its path, or values in its query, the tool's input is a
    class of its own in `adapter/mcp/`, `<Tool>Input` (or, when several tools take the same values, one shared `<Thing>Input`, such as `WineVersionInput`), holding those values by name and the
    request type under one field, so the request's schema still comes whole from the same type:
    `{"wineId": "...", "wine": {...}}`. A refusal then names the request's fields under that
    field, `wine.producer`, as Jackson already names a malformed one: the tool rewrites the
    `Invalid` its form and its use case throw, whose fields are the request's own.
  - A tool with no input at all takes `NoInput`.
- Its output is the endpoint's response type, so an agent reads what Console reads; where the
  endpoint answers 204, the tool answers `NoOutput`, `{}`. A use case that
  only tools call, such as adding many wines at once, has a response type of its own, in
  `adapter/mcp/`.
- A use case needn't have an endpoint to have a tool: one made for agents, which nothing else calls,
  has only its tool, and its file says so.
- Its title and description are written for the agent: what the tool does, in a sentence or two;
  what the input's fields mean, where the schema alone doesn't say; and what a repeat does. They're in
  English only: the agent works with the person in any language, and the codes it reads are the
  API's.
- An agent sees a module's tools only where they apply: a product's tools are listed to an agent only
  while its account has that product on, and a base module's always (see
  `modules/platform/mcp/mcp.md`). A tool needs nothing of its own for this: its module is its
  `sends`' use case's.
- Its hints: `readOnly` for a query; `destructive` for one that removes something, so the agent
  asks its person first; `idempotent` for one that a repeat leaves as it was.

## Repeating a call

An agent's model may call a tool again after a timeout or a failure it can't read, with whatever
arguments it chooses then, so no key ties the two calls together (see `commands.md`, Idempotency). A
tool is made safe to repeat by what it does:

| A tool that | Repeated |
|---|---|
| Reads | Reads again |
| Changes something, carrying the version it read | Refused `conflict.stale` once the first landed. The agent reads the thing again and sees its change there |
| Sets a state, such as publishing | Leaves it as it is |
| Removes something | Finds it gone, `not_found`. Nothing more is lost |
| Adds something | Refused as a duplicate of what the first call added, naming it, so the agent knows it's done, where the module tells its things apart by what they hold. A thing that can't be told apart, such as a draft wine with no producer, is added again, as a second click in Console would add it |

A tool's description tells the agent this, so it reads a stale or duplicate refusal as "already done"
rather than trying again.

## Testing

- Each tool has a test through `McpTest` that it answers what its endpoint answers, and one that a
  refusal arrives as a tool error with the endpoint's code. A tool-only use case is tested like any
  other, through `UseCaseTest`, with an `AgentActor`.
- A module's permissions test checks its `agents` list, so opening a permission is seen in review.
