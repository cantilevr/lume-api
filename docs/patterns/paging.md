# Paging

How lists are returned a page at a time: cursors, the page's shape, sorting, totals and filters.

## Pages

- A list is returned a page at a time, continued by an opaque cursor, never by page numbers: nothing
  is skipped or repeated when items are added or removed between pages, and every page is as fast as
  the first. The one exception is a list whose first sort column can be empty: its later pages read
  from the start of the account's rows (see `modules/platform/web/paging.md`).
- A page is `{"items": [...], "next": "..."}`. `next` is `null` on the last page.
- `?after=<cursor>` continues after a cursor; without it, the first page.
- `?limit=<n>` asks for how many: 50 if not given, from 1 to 200. Outside that is refused with
  `request.invalid`, `limit` as `paging.limit.invalid` with `min` and `max`, never quietly capped.
- A cursor is base64url of the list's sort and filters, and the last item's sort values and id.
  Clients never read or build one. A cursor that can't be read, or from another sort or other
  filters, is refused with `request.invalid`, `after` as `paging.cursor.invalid`. One edited by hand
  into another that reads isn't caught: its page may be wrong, but only ever of the caller's own
  rows.

## Sorting

- Each list declares the orders it offers, and which is the default. `?sort=` picks another:
  `?sort=name`, or `?sort=-added` for newest first.
- Every order a list offers has an index behind it, and ends with the id, so items with the same
  value never swap places between pages.
- A list that offers `?sort=` refuses an order it doesn't offer with `request.invalid` on `sort`. A
  list that offers no other order doesn't declare `sort`, so it's ignored, as any undeclared parameter.

## Totals

- A list may offer a total. When it does, `?count=true` adds `"total": 128` to the page. Counting is a
  separate query, run only when asked.

## Filters

- A list's filters are its own, each a query parameter named after what it filters:
  `?region=douro`.
- Several filters combine with "and".
- A cursor remembers its sort and its filters; changing either starts from the first page.
- A query parameter the list doesn't declare, a filter or `?count=` included, is ignored.
