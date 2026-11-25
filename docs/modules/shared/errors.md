# Errors

```mermaid
classDiagram
  class Refusal {
    <<sealed exception>>
    +ErrorCode code
    +Map params
  }
  class Refused
  class Invalid {
    +List~FieldError~ errors
  }
  class NotFound
  class NotAllowed
  class Conflict
  class TryLater {
    +Duration retryAfter
  }
  Refusal <|-- Refused
  Refusal <|-- Invalid
  Refusal <|-- NotFound
  Refusal <|-- NotAllowed
  Refusal <|-- Conflict
  Refusal <|-- TryLater
  class FieldError {
    +String field
    +ErrorCode code
    +Map params
  }
  class ErrorCode {
    +Module module
    +String thing
    +String problem
    +String key
  }
  class Fields {
    +field(name, build) T
    +orThrow()
  }
  class ProblemHandler {
    +toProblem(refusal) ProblemDetail
  }
  Invalid --> FieldError
  Fields ..> Invalid
  ProblemHandler ..> Refusal
```

| Refusal | Status |
|---|---|
| `Refused` | 422, with its code |
| `Invalid` | 422, `request.invalid`, with an entry per field |
| `NotFound` | 404 |
| `NotAllowed` | 403 |
| `Conflict` | 409 |
| `TryLater` | 429 or 503, with `Retry-After` |

- Refusals are exceptions, so a refused command's transaction rolls back by itself.
- `ErrorCode` is built from its module, like a permission, and reads `account.name.too_long`. Each
  module declares its codes in one place. Each use case's possible codes are listed in its module's
  doc.
- `Fields` builds every value type from a request and collects every refusal; `orThrow` throws
  `Invalid` with all of them.
- `ProblemHandler` turns a `Refusal` into a problem details response; anything else is a 500, logged,
  with no detail sent.
