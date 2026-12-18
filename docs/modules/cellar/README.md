# cellar

The Cellar product: a seller's wines, shown to buyers through a shared link, and read in from the
seller's own files by an import. A wine is a listing, kept by `listing`, with what makes it a wine: its
producer, region, grapes, vintage, alcohol and technical sheet, and whether it's published.

| Part | Holds |
|---|---|
| [Domain](domain.md) | The wine, the import and their value types |
| [Application](application.md) | The services, the port to the AI model, views, permissions, errors and flows |
| [Web](web.md) | The controllers, and their requests and responses |
| [Tools](mcp.md) | The tools a seller's agent calls through the MCP server, and their arguments and answers |
| [Persistence](persistence.md) | The tables, their policies, the collation and the repositories |
| [Jobs](jobs.md) | The daily file sweep and import cleanup |
| [Test fixtures](testing.md) | `aWine()`, `aPublishedWine()`, `anImport()`, the fake model and the sample files |
| `use-cases/` | One file per use case: its command or query, permission, refusals and flow |

## Use cases

The `OWNER` holds every use case unless it says otherwise. Every endpoint under `/accounts/{accountId}`
is refused with `product.off` while the account has Cellar off.

| Use case | Kind | Endpoint | Permission, held by |
|---|---|---|---|
| [Add a wine](use-cases/add-wine.md) | Command | `POST /accounts/{accountId}/cellar/wines` | `cellar:wines:add` |
| [Add wines](use-cases/add-wines.md) | Command | None: the tool `cellar_add_wines` | `cellar:wines:add` |
| [Change a wine](use-cases/change-wine.md) | Command | `PUT /accounts/{accountId}/cellar/wines/{wineId}` | `cellar:wines:change` |
| [Remove a wine](use-cases/remove-wine.md) | Command | `DELETE /accounts/{accountId}/cellar/wines/{wineId}` | `cellar:wines:remove` |
| [Publish a wine](use-cases/publish-wine.md) | Command | `PUT /accounts/{accountId}/cellar/wines/{wineId}/published` | `cellar:wines:publish` |
| [Unpublish a wine](use-cases/unpublish-wine.md) | Command | `DELETE /accounts/{accountId}/cellar/wines/{wineId}/published` | `cellar:wines:unpublish` |
| [List the wines](use-cases/list-wines.md) | Query | `GET /accounts/{accountId}/cellar/wines` | `cellar:wines:list` |
| [Get a wine](use-cases/get-wine.md) | Query | `GET /accounts/{accountId}/cellar/wines/{wineId}` | `cellar:wines:view` |
| [Suggest producers, regions and grapes](use-cases/suggest.md) | Query | `GET /accounts/{accountId}/cellar/suggestions` | `cellar:wines:list` |
| [Count the wines named only in a language](use-cases/count-named-only-in.md) | Query | `GET /accounts/{accountId}/cellar/named-only-in` | `cellar:wines:list` |
| [Prepare a photo upload](use-cases/prepare-photo-upload.md) | Query | `POST /accounts/{accountId}/cellar/wines/{wineId}/photo/upload` | `cellar:photos:upload` |
| [Change the photo](use-cases/change-photo.md) | Command | `PUT /accounts/{accountId}/cellar/wines/{wineId}/photo` | `cellar:photos:change` |
| [Remove the photo](use-cases/remove-photo.md) | Command | `DELETE /accounts/{accountId}/cellar/wines/{wineId}/photo` | `cellar:photos:remove` |
| [Prepare a technical sheet upload](use-cases/prepare-sheet-upload.md) | Query | `POST /accounts/{accountId}/cellar/wines/{wineId}/sheet/upload` | `cellar:sheets:upload` |
| [Change the technical sheet](use-cases/change-sheet.md) | Command | `PUT /accounts/{accountId}/cellar/wines/{wineId}/sheet` | `cellar:sheets:change` |
| [Remove the technical sheet](use-cases/remove-sheet.md) | Command | `DELETE /accounts/{accountId}/cellar/wines/{wineId}/sheet` | `cellar:sheets:remove` |
| [Sweep unused files](use-cases/sweep-unused-files.md) | Command | None: a daily job | `cellar:files:sweep`, system |
| [Delete finished imports](use-cases/delete-finished-imports.md) | Command | None: a daily job | `cellar:imports:delete`, system |
| [List the sellers](use-cases/list-sellers.md) | Query | `GET /cellar/sellers` | `cellar:sellers:list`, anonymous |
| [Get a seller](use-cases/get-seller.md) | Query | `GET /cellar/sellers/{address}` | `cellar:sellers:view`, anonymous |
| [List a seller's wines](use-cases/list-seller-wines.md) | Query | `GET /cellar/sellers/{address}/wines` | `cellar:catalogue:list`, anonymous |
| [Get a seller's wine](use-cases/get-seller-wine.md) | Query | `GET /cellar/sellers/{address}/wines/{wineId}` | `cellar:catalogue:view`, anonymous |
| [Prepare an import upload](use-cases/prepare-import-upload.md) | Query | `POST /accounts/{accountId}/cellar/imports/upload` | `cellar:imports:upload` |
| [Start an import](use-cases/start-import.md) | Command | `POST /accounts/{accountId}/cellar/imports` | `cellar:imports:start` |
| [Unpublish the unnamed wines](use-cases/unpublish-unnamed.md) | Command | None: the listener `cellar:unpublish-unnamed`, on `account`'s `LanguagesChanged` | `cellar:wines:unpublish-unnamed`, system |
| [Run an import](use-cases/run-import.md) | Command | None: the listener `cellar:run-import`, on `ImportStarted` | `cellar:imports:run`, system |
| [Get an import](use-cases/get-import.md) | Query | `GET /accounts/{accountId}/cellar/imports/{importId}` | `cellar:imports:view` |

- A seller's agent keeps the catalogue through the tools in [Tools](mcp.md): listing, reading, adding
  (one wine, or up to 50 with Add wines), changing, publishing, unpublishing and removing wines, and the
  suggestions. Each sends the same use case as its endpoint. The permissions open to agents are the
  wines' own: an agent never touches photos, sheets or imports.
- A wine the same as another of the account's, its producer, vintage and a name alike, is refused with
  `cellar.wine.duplicate`, naming the other, whether it's added, changed or added by an agent; an
  import leaves such drafts out.
- Changing a wine is a `PUT` of the whole form: its facts, name, tasting notes and offers, since the
  seller edits them in one go.
- The public endpoints name an address, not an account, so the dispatcher can't check the product.
  The use case does: an unknown address, or an account with Cellar off, answers 404
  `cellar.seller.not_found`.

## What it needs from other modules

| Module | Function | For |
|---|---|---|
| `listing` | `create`, `change`, `changePhoto`, `removePhoto`, `remove` | Each wine's listing, in the wine's transaction |
| `listing` | `get`, `getAll` | Reading each wine's listing, and the names the duplicate check compares |
| `listing` | `check` | Add wines: each wine's listing checked against `listing`'s rules before any is written |
| `platform` | `TransactionLocks`, `LockSpace.WINE_IDENTITY` | The duplicate check's lock, one per account |
| `listing` | `nameOnlyIn` | Unpublishing the wines a removed language leaves without a name, and counting them before |
| `listing` | `photoRules` | Preparing and accepting a wine's photo |
| `account` | `byAddress(address)` | The public endpoints: the account behind an address |
| `account` | `addressesWith(product, page)` | List the sellers: the addresses of the accounts with Cellar on |
| `account` | `get(accountId)` | The seller's name, logo, WhatsApp, products and languages |
| `account` | `LanguagesChanged`, an event | Unpublishing the wines a removed language leaves without a name |
| `platform` | `FileIntake` | Photos, sheets and import files |

## What it publishes

| Event | When | Heard by |
|---|---|---|
| `WineAdded` | A wine is added, by the seller, by their agent, or as an import's draft | Console, through the account's stream |
| `WineChanged` | A wine's facts, listing, photo or sheet change | Console, through the account's stream |
| `WinePublished` | A wine is published | Console, through the account's stream |
| `WineUnpublished` | A wine goes back to a draft | Console, through the account's stream |
| `WineRemoved` | A wine is removed | Console, through the account's stream |
| `ImportStarted` | An import is started | `cellar`'s own listener, which runs it |
| `ImportFinished` | An import is done, or has failed | Console, through the account's stream, as every account event |
