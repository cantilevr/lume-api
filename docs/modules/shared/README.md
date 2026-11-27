# shared

The values the modules share to talk about the business. It depends on nothing, and `platform` and
every module depend on it. Drawn as Foundation builds it.

| Part | Holds |
|---|---|
| [Values](values.md) | `AccountId`, `PersonId`, `Email`, `Language`, `Module`, `ValueSchema` |
| [Errors](../platform/error/errors.md) | `Refusal` and its kinds, `ErrorCode`, `FieldError`, `SharedErrors`, drawn with the rest of the errors |
