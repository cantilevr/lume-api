# catalogue

A base module: what an account sells. An item is anything sold (a wine, a dish), with its name, its
description, its photo and its offers. It belongs to no product: the products that sell things
(`cellar` now, `menu` with its release) keep their own facts about an item in their own schema, linked
by the item's id, and change items through `CatalogueApi`.

| Part | Holds |
|---|---|
| [Domain](domain.md) | The item, its offers and their value types |
| [Application](application.md) | The front door, the services, permissions, errors and the `Api`'s implementation |
| [Persistence](persistence.md) | The tables, their policies and the repository |
| [Jobs](jobs.md) | The daily photo sweep |
| [Test fixtures](testing.md) | `anItem()` |

## Use cases

None reached from the web: `catalogue` has no endpoints. The products' use cases change items through
`CatalogueApi`, inside their own transaction, so each product's permissions and product check stay
where they are, and each product's form is one request.

| Use case | Kind | Endpoint | Permission, held by |
|---|---|---|---|
| [Sweep unused photos](use-cases/sweep-unused-photos.md) | Command | None: a daily job | `catalogue:photos:sweep`, system |

## What it offers other modules

| Through | Function | Called by |
|---|---|---|
| `CatalogueApi` | `create`, `change`, `changePhoto`, `removePhoto`, `remove` | `cellar`'s `WineStore` |
| `CatalogueApi` | `get`, `getAll` | `cellar`'s `WineReader` |
| `CatalogueApi` | `photoRules` | `cellar`, to prepare and accept a wine's photo |

## One item, one product, for now

An item carries no owner. During the Cellar release only `cellar` creates items, so none is shared.
Whether a restaurant's menu can point at its Cellar wines, or keeps its own, is the Menu release's to
decide; nothing here closes either way.
