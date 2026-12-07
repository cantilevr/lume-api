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
  Page ..> Cursor
  PageRequest ..> Cursor
  Cursor ..> Position
  PageResponse ..> Page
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
  producer. Such a list sorts empty values last (`nulls last`), its index too, and its keyset
  condition is written for them: a row comparison can't hold a `null`, so the repository spells out
  each column's step, treating `null` as after every value.
