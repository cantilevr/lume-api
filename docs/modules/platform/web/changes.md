# Changes

```mermaid
classDiagram
  class Change~T~ {
    <<sealed>>
    Keep
    Set(value)
    Clear
    +or(current) T
  }
```

- `Change` is an updatable field of a `PATCH` request (see Changes in `requests.md`): `Keep` when the
  field is missing, `Clear` when it's `null`.
- `or(current)` resolves it against the current value, which the service does before calling the
  entity, so the domain never sees a `Change`.
