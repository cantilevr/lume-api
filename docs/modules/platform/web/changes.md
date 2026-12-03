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
  class ChangeDeserializer {
    <<Jackson>>
  }
  class ChangeSerializer {
    <<Jackson>>
  }
  class ChangeSchemas {
    <<springdoc ModelConverter>>
  }
  ChangeDeserializer ..> Change
  ChangeSerializer ..> Change
  ChangeSchemas ..> Change
```

- `Change` is an updatable field of a `PATCH` request (see Changes in `requests.md`): `Keep` when the
  field is missing, `Clear` when it's `null`. `ChangeDeserializer`, registered once in `JsonConfig`,
  reads it.
- `Clear` is a `Change<Nothing?>`, so only a field that can be cleared, `Change<String?>`, holds one
  once `Fields.change` has built it; a field that can't, `Change<String>`, is refused there instead.
  A request's `Change` reaches a command only through `Fields.change`, never resolved with `or`
  directly: Jackson can't see nullability, so a request's `Change<String>` may still hold `Clear`.
- `ChangeSerializer`, registered beside it, writes a `Change` as `{"change": "keep"}`,
  `{"change": "clear"}` or `{"change": "set", "value": ...}`, so a command that carries one hashes
  differently for each (see Idempotency in `commands.md`). Nothing reads that form back.
- `ChangeSchemas` writes a `Change` field into the spec as its value's schema, optional, and nullable
  only for `Change<T?>`.
- `or(current)` resolves it against the current value, which the service does before calling the
  entity, so the domain never sees a `Change`.
