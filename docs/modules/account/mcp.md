# account: tools

Its tool for agents, `GetAccountTool` in `adapter/mcp/`, collected by `platform`'s MCP server (see
`platform/mcp/mcp.md` and `patterns/agents.md`).

```mermaid
classDiagram
  class GetAccountTool {
    <<ToolDefinition>>
    account_get_account
    +run(NoInput) AccountResponse
  }
  class NoInput {
    <<platform>>
  }
  class AccountResponse {
    <<web>>
  }
  GetAccountTool --> Dispatcher
  GetAccountTool ..> NoInput
  GetAccountTool ..> AccountResponse
```

| Tool | Sends | Input | Output | Hints |
|---|---|---|---|---|
| `account_get_account` | [`GetAccount.Query`](use-cases/get-account.md) | `NoInput` | `AccountResponse`, as `GET /accounts/{accountId}` answers | Read-only |

- The account is the agent's own, from the `AgentActor`; the tool takes nothing.
- Its answer is the endpoint's: the account's name, logo, WhatsApp, address, products, languages and
  `version`, and `permissions`, which for an agent are only those open to agents that its person's
  role grants, limited to the products that are on (see `AccountAccess` in `application.md`). So an
  agent learns from it which languages a wine's texts may be in, and which tools it may call.
- Its title is "Read the account". Its description, for the agent: "Read the lume account you're
  connected to: its name, its languages (the first is its main one, and any text you write, such as
  a wine's name, may be in these only), the products it has on, and the permissions you hold in it.
  Call it first."

## Refusals

Its endpoint's, as a tool error (see `use-cases/get-account.md`). An agent reaches only its own
account, so none of them is expected: a 403 from the machinery means the person may no longer
connect agents, and every other tool is refused the same way.

## Tests

`GetAccountToolTest`, through `McpTest`, with an agent from `identity`'s `aConnection(...)`:

- `tools/list` lists it read-only, with its committed schemas, with no session, `cacheScope`
  private and a `ttlMs` of 5 minutes; and lists no other `account` tool.
- It answers what `GET /accounts/{accountId}` answers the agent's person, but for `permissions`,
  which are the agent's: with Cellar on, `account:accounts:view`, `cellar:wines:add`,
  `cellar:wines:change`, `cellar:wines:list`, `cellar:wines:publish`, `cellar:wines:remove`,
  `cellar:wines:unpublish` and `cellar:wines:view`.
- The call's request line has the agent as its actor, and the tool.
- An agent whose person's role no longer grants `identity:agents:connect` (their membership
  removed) is refused with `access.denied`, as a tool error.

`ToolSchemasTest` holds its output to `AccountResponse`'s in the spec.
