# listing

A base module: what an account sells. A listing is anything sold (a wine, a dish), with its name, its
description, its photo and its offers. It belongs to no product: the products that sell things
(`cellar` now, `menu` with its release) keep their own facts about a listing in their own schema, linked
by the listing's id, and change listings through `ListingApi`.

| Part | Holds |
|---|---|
| [Domain](domain.md) | The listing, its offers and their value types |
| [Application](application.md) | The front door, the services, permissions, errors and the `Api`'s implementation |
| [Web](web.md) | The spec schemas of its value types, which a product's requests refer to |
| [Persistence](persistence.md) | The tables, their policies and the repository |
| [Jobs](jobs.md) | The daily photo sweep |
| [Test fixtures](testing.md) | `aListing()` |

## Use cases

None reached from the web: `listing` has no endpoints. The products' use cases change listings through
`ListingApi`, inside their own transaction, so each product's permissions and product check stay
where they are, and each product's form is one request.

| Use case | Kind | Endpoint | Permission, held by |
|---|---|---|---|
| [Sweep unused photos](use-cases/sweep-unused-photos.md) | Command | None: a daily job | `listing:photos:sweep`, system |

## What it offers other modules

| Through | Function | Called by |
|---|---|---|
| `ListingApi` | `create`, `change`, `changePhoto`, `removePhoto`, `remove` | `cellar`'s `WineStore` |
| `ListingApi` | `check`: refuses a new listing exactly as `create` would, writing nothing, in the caller's transaction | `cellar`'s Add wines, checking each wine before writing any |
| `ListingApi` | `get`, `getAll` | `cellar`'s `WineReader` |
| `ListingApi` | `nameOnlyIn` | `cellar`, unpublishing the wines a removed language leaves without a name, and counting them before |
| `ListingApi` | `photoRules` | `cellar`, to prepare and accept a wine's photo |
| `ListingRules`, `ListingCodes` | The limits, and every code `listing` refuses with, as constants | `cellar`'s controllers and value schemas |

## One listing, one product, for now

A listing carries no owner. During the Cellar release only `cellar` creates listings, so none is shared.
Whether a restaurant's menu can point at its Cellar wines, or keeps its own, is the Menu release's to
decide; nothing here closes either way.
