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
  class Conflict {
    +Duration? retryAfter
  }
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
    +change(name, build) Change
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
| `Conflict` | 409, with `Retry-After` when it carries a retry time |
| `TryLater` | 429 or 503, with `Retry-After` |

- Refusals are exceptions, so a refused command's transaction rolls back by itself.
- `ErrorCode` is built from its module, like a permission, and reads `account.name.too_long`. Each
  module declares its codes in one place. Each use case's possible codes are listed in its module's
  doc.
- `Fields` builds every value type from a request and collects every refusal; `orThrow` throws
  `Invalid` with all of them.
- `ProblemHandler` turns a `Refusal` into a problem details response; anything else is a 500, logged,
  with no detail sent.

## The machinery's own codes

Declared in `SharedErrors`, with no prefix. Every endpoint can answer with them.

| Status | Code | When |
|---|---|---|
| 400 | `request.malformed` | The body isn't valid JSON |
| 400 | `request.idempotency_key.missing` | A change without its key |
| 400 | `request.idempotency_key.invalid` | A key that isn't a UUID |
| 401 | `auth.required` | No credentials, or a session that ended or doesn't exist |
| 403 | `access.denied` | The actor doesn't hold the permission |
| 403 | `product.off` | The account doesn't have that product on |
| 404 | `request.route_unknown` | No such path |
| 405 | `request.method_not_allowed` | The path exists, but not with that method |
| 409 | `conflict.stale` | The version moved on |
| 409 | `command.in_progress` | The same command is still running, with `Retry-After` |
| 409 | `command.already_done` | Done, but its result was lost |
| 415 | `request.unsupported_type` | A body that isn't JSON |
| 422 | `request.invalid` | Field errors |
| 422 | `command.id_reused` | The same key with a different request |
| 500 | `server.error` | Anything unexpected, logged, with no detail sent |
| 503 | `server.unavailable` | Starting or stopping, with `Retry-After` |

409 is for the state of what a request targets, 429 for the client's own rate, 503 for the server's.
