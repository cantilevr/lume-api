# Paging

```mermaid
classDiagram
  class PageRequest {
    +Cursor? after
    +Int limit
    +Boolean count
    +of(after, limit, count)$ PageRequest
  }
  class Cursor {
    <<value class>>
    +String value
    +encode(sort, filters, sortValues, id)$ Cursor
    +decode(sort, filters, sortValues) Position
  }
  class Position {
    +List~String?~ sortValues
    +UUID id
  }
  class Page~T~ {
    +List~T~ items
    +Cursor? next
    +Long? total
  }
  class PageResponse~T~ {
    +List~T~ items
    +String? next
    +Long? total
    +of(page, item)$ PageResponse
  }
  class PageSchemas {
    <<ModelConverter>>
  }
  class Keyset {
    <<platform.persistence>>
    +Keyset(columns, id)
    +Int sortValues
    +List~SortField~ order
    +after(Position?) Condition
  }
  Page ..> Cursor
  PageRequest ..> Cursor
  Cursor ..> Position
  PageResponse ..> Page
  Keyset ..> Position
```

- `PageRequest.of` is built from `?after=`, `?limit=` and `?count=`, with the limits of `paging.md`:
  an empty `after` is the first page, no `limit` is 50, and a limit outside 1 to 200 is refused on
  `limit` with `paging.limit.invalid`, `min` and `max`. The controller declares `limit` as an
  integer, so a value that isn't one is the machinery's 400 `request.malformed`.
- `Cursor` is opaque to clients: base64url, without padding, of JSON holding the list's sort, its
  filters, the last item's sort values and its id. `decode` is given the sort, the filters and how
  many sort values the list's order has, and refuses a cursor that can't be read or doesn't match
  them on `after` with `paging.cursor.invalid`. Its `toString()` doesn't print it.
- A use case answers a `Page`; the controller answers `PageResponse.of(page, item)`, `next` as the
  cursor's string. `PageSchemas`, a springdoc `ModelConverter`, names its schema after its item type,
  `AccountResponsePage` (see `openapi.md`).
- The paging codes are in `PlatformErrors` but not in its `all`: only a paged endpoint can answer them,
  so it names them in its `@Refuses`.
- A sort value may be `null`, for a list sorted by a column that can be empty, such as a draft wine's
  producer. Every list sorts empty values last (`nulls last`), its index too.
- **`Keyset`**, in `platform.persistence`, is a list's order: its sort columns, each ascending, then
  its id. A repository declares one per order and builds its query from it: `decode` takes its
  `sortValues`, `orderBy` its `order`, each column `nulls last` then the id, and `where` its
  `after(position)`, no condition for the first page.
- `after` spells out the keyset condition column by column, since a row comparison can't hold a
  `null`: a row is after the cursor's when, for some column, every column before it equals the
  cursor's value (`is null` for an empty one) and that column is after its value, or, past the last
  column, its id is greater. A column is after a value when it's greater or empty, and nothing is after
  an empty value.
- That condition is an `or`, which Postgres can't seek the index with, so `after` also bounds the
  first column, joined with `and`, where it can: `is null` when the cursor's first value is empty,
  since every row after it is empty there too, and `>= value` when the column can't be empty (jOOQ's
  `nullable()`). The list then starts reading at the cursor. A first column that can be empty, after a
  cursor whose value is set, has no bound, as `>= value or is null` doesn't seek either: such a list
  reads from its start, within the account for a customer table, and filters, which a list of hundreds
  of rows, as an account's wines, can afford.
- A cursor's values are text, each converted to its column's type; a column given with a collation
  (`name collate account.pt_primary`) compares and sorts in it. A value that doesn't convert, which
  only a cursor edited by hand holds, as `"abc"` for a vintage, isn't refused: jOOQ reads it as empty,
  and the page leaves rows out. Only the caller's own rows are read, so it's left so. `KeysetTest` pages the test module's
  widgets by two columns that can be empty; the accounts list's tests page by a name that can't.
