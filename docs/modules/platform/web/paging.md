# Paging

```mermaid
classDiagram
  class PageRequest {
    +Cursor? after
    +Int limit
    +Boolean count
  }
  class Cursor {
    <<value class>>
    +String value
    +encode(sortValues, id)$ Cursor
    +decode() List
  }
  class Page~T~ {
    +List~T~ items
    +Cursor? next
    +Long? total
  }
  Page ..> Cursor
  PageRequest ..> Cursor
```

- `PageRequest` is built from `?after=`, `?limit=` and `?count=`, with the limits of `paging.md`.
- `Cursor` is opaque to clients: base64 of the last item's sort values and id, with its sort and
  filters, so a cursor from another sort or other filters is refused.
