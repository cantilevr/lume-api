# cellar: tools

The tools a seller's agent calls through the MCP server, in `adapter/mcp/`, one class each, named
after its use case: `ListWinesTool`, `GetWineTool`, `SuggestTool`, `AddWineTool`, `AddWinesTool`,
`ChangeWineTool`, `PublishWineTool`, `UnpublishWineTool`, `RemoveWineTool`. Each sends the same
command or query as the endpoint it mirrors, through the dispatcher, with the same request and
response types, so it's held by the same permission, refused the same way, and seen in Console when
its page next loads. How the server runs a tool, the schemas and the refusals as tool errors are
`platform`'s (see `platform/mcp/mcp.md`).

```mermaid
classDiagram
  class AddWineTool {
    <<ToolDefinition>>
  }
  class ChangeWineTool {
    <<ToolDefinition>>
  }
  class AddWinesTool {
    <<ToolDefinition>>
  }
  class PublishWineTool {
    <<ToolDefinition>>
  }
  class UnpublishWineTool {
    <<ToolDefinition>>
  }
  class RemoveWineTool {
    <<ToolDefinition>>
  }
  class AddWinesInput {
    +List~AddWineRequest~ wines
  }
  class AddWinesResponse {
    +List~AddWinesItemResponse~ results
  }
  class AddWinesItemResponse {
    +Int index
    +WineResponse? wine
    +ProblemDetail? problem
  }
  class GetWineInput {
    +UUID wineId
  }
  class ChangeWineInput {
    +UUID wineId
    +ChangeWineRequest wine
  }
  class WineVersionInput {
    +UUID wineId
    +Long version
  }
  class ListWinesInput {
    +WineFiltersRequest filters = none
    +String? after
    +Int? limit
    +Boolean? count
  }
  class SuggestInput {
    +SuggestionField field
    +String prefix
  }
  AddWineTool ..> WineForm : the wine's facts and listings, as WineController
  ChangeWineTool ..> WineForm : as WineController
  ChangeWineTool ..> ChangeWineInput
  AddWinesTool ..> WineForm : each wine's
  AddWinesTool ..> AddWinesInput
  AddWinesTool ..> AddWinesResponse
  AddWinesResponse --> AddWinesItemResponse
  PublishWineTool ..> WineVersionInput
  UnpublishWineTool ..> WineVersionInput
  RemoveWineTool ..> WineVersionInput
  RemoveWineTool ..> NoOutput : as the endpoint's 204
```

| Tool | Use case | Arguments | Answers | Hints |
|---|---|---|---|---|
| `cellar_list_wines` | [List the wines](use-cases/list-wines.md) | `ListWinesInput`: the filters (status, producer, region, grape) and the page's `after`, `limit`, `count` | `WineResponsePage` | Read only |
| `cellar_get_wine` | [Get a wine](use-cases/get-wine.md) | `GetWineInput` | `WineResponse` | Read only |
| `cellar_suggest` | [Suggest producers, regions and grapes](use-cases/suggest.md) | `SuggestInput`: `field` (`producer`, `region` or `grape`) and `prefix` | `SuggestionsResponse` | Read only |
| `cellar_add_wine` | [Add a wine](use-cases/add-wine.md) | `AddWineRequest` | `WineResponse` | None |
| `cellar_add_wines` | [Add wines](use-cases/add-wines.md) | `AddWinesInput`: 1 to 50 `AddWineRequest` | `AddWinesResponse` | None |
| `cellar_change_wine` | [Change a wine](use-cases/change-wine.md) | `ChangeWineInput`: the wine's id, and the whole form with its `version` | `WineResponse` | Idempotent |
| `cellar_publish_wine` | [Publish a wine](use-cases/publish-wine.md) | `WineVersionInput` | `WineResponse` | Idempotent |
| `cellar_unpublish_wine` | [Unpublish a wine](use-cases/unpublish-wine.md) | `WineVersionInput` | `WineResponse` | Idempotent |
| `cellar_remove_wine` | [Remove a wine](use-cases/remove-wine.md) | `WineVersionInput` | `NoOutput`, `{}` | Destructive, idempotent |

- **The arguments are the endpoint's, in one object,** since a tool takes one: the path's `wineId`, the
  query's filters, version and page, and the body. `ChangeWineInput` wraps `ChangeWineRequest`
  rather than copying it, so a field added to the form reaches the tool; `ChangeWineTool` names every
  field a refusal holds under `wine.`, the form's and the service's alike, as the agent sent it, since
  `WineForm` and the service name them by the form's own paths. `ListWinesInput` and
  `SuggestInput` hold the query string's parameters, read with the same rules (see `web.md`):
  `filters` may be left out, for none, and `SuggestInput.field` is a `SuggestionField` read by its
  key with `SuggestionFieldKey`, a deserializer beside it, so anything but `producer`, `region` or
  `grape`, `PRODUCER` included, is malformed on `field`; its schema is a string of the three keys.
- **Each description tells the agent what Console's screens tell the seller,** in English, the
  language agents are prompted in: that a wine is added as a draft and published apart; that `name`
  and `notes` are `{pt, en}` in the account's languages, which `account_get_account`
  answers, and that a text in a language the account has since removed is still answered, but hidden from
  buyers and in Console; that `alcohol` is in tenths of a percent and a price is whole cents and its currency, VAT included; that a change sends the whole
  wine with the `version` it read, and a stale version means reading it again; that offers are told
  apart by `volumeMl` and `units`, an offer sent with the size and units of one the wine has keeping
  it at the price sent, so one given another size or units is a new one, and buyers' carts drop the
  old;
  that a wine already in the catalogue is refused as `cellar.wine.duplicate`, naming it, so after a
  failed or timed-out add the agent looks there before adding again; and that photos and technical
  sheets are kept in Console.
- **Safe to repeat.** Changing, publishing, unpublishing and removing carry the version the agent read:
  a repeat after the first succeeded is refused as `conflict.stale`, or `cellar.wine.not_found` once
  removed, and changes nothing. Publishing a published wine, or unpublishing a draft, at its current
  version, changes nothing either. Adding is the one that would make a second wine: the duplicate
  check refuses it (see `application.md`), but a wine with no producer or no name can't be checked,
  and an agent adds such a draft as Console does, so a repeat adds it twice, as a second click in
  Console would. So the tools are marked idempotent where a repeat changes
  nothing, and the adds aren't.
- **`cellar_remove_wine` is marked destructive,** so a client asks the person before it runs.
- **`cellar_add_wines`** builds each wine with `WineForm` through its own `Fields`, so one wine's bad
  values refuse that wine alone, and maps each refused wine to `problem` with `Problems.of`, the same
  problem details as adding it alone: `problem` is that `ProblemDetail`, written as a tool error's is,
  and its schema is the spec's `Problem` component (`@Schema(ref)`). The call as a whole is refused
  for no wines, or over 50, which `wines`' schema says as `minItems` and `maxItems`, and when a wine
  can't be read at all (a field missing that `AddWineRequest` requires, one of the wrong type, or
  one it doesn't have), since the arguments are read whole before the tool runs: that's the agent
  not following the schema, not a bad row.
- **What's left out:** the photo, the technical sheet and import, which upload files, and counting the
  wines named only in a language, which only Console's language settings ask. Their permissions are not
  open to agents (see `application.md`).
- Every tool is under `/accounts/{accountId}` in effect: it runs in the agent's account, from its
  `AgentActor`, never one it names, and is refused with `product.off` while the account has Cellar off.
