# Errors

`shared`'s value types can't throw these, since `shared` depends on nothing: they throw `shared`'s
own `InvalidValue(code, params)`, which `ProblemHandler` answers like `Refused`, a 422 with its code.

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
  class Malformed {
    +List~FieldError~ errors
  }
  class Unauthenticated
  class NotFound
  class NotAllowed
  class Conflict
  class TryLater {
    +Duration retryAfter
  }
  class Unavailable
  Refusal <|-- Refused
  Refusal <|-- Invalid
  Refusal <|-- Malformed
  Refusal <|-- Unauthenticated
  Refusal <|-- NotFound
  Refusal <|-- NotAllowed
  Refusal <|-- Conflict
  Refusal <|-- TryLater
  Refusal <|-- Unavailable
  class FieldError {
    +String field
    +ErrorCode code
    +Map params
  }
  class ErrorCode {
    <<value class>>
    +String key
  }
  class Fields {
    +field(name, build) T
    +change(name, build) Change
    +orThrow()
  }
  class ProblemHandler {
    +refusal(refusal) Problem
  }
  class Problems {
    <<object>>
    +of(status, code, params, retryAfter, errors) Problem
    +of(refusal) Problem
    +of(value InvalidValue) Problem
    +unreadable(cause) Problem
    +malformed(field) Problem
    +allowing(problem, methods) Problem
    +answer(request, response, status, code, json)
    +answer(request, response, problem, json)
  }
  Invalid --> FieldError
  Malformed --> FieldError
  Fields ..> Invalid
  ProblemHandler ..> Refusal
  ProblemHandler ..> Problems
```

| Refusal | Status |
|---|---|
| `Refused` | 422, with its code |
| `Invalid` | 422, `request.invalid`, with an entry per field |
| `Malformed` | 400, with its code: a request the machinery can't act on, such as a change without its `Idempotency-Key`; and its field errors, if any, as `request.malformed` with an entry per field, for a value a controller parses itself, such as `cellar`'s `ids[i]` |
| `Unauthenticated` | 401, with its code: credentials missing (`auth.required`, from `Admission`, for the anonymous actor) or not working, such as a sign-in link's token (`identity.link.invalid`) |
| `NotFound` | 404 |
| `NotAllowed` | 403 |
| `Conflict` | 409 |
| `TryLater` | 429, with `Retry-After` |
| `Unavailable` | 503, `server.unavailable`, without `Retry-After`: a service the API needs, such as R2, timed out, answered 5xx or couldn't be reached |

- Refusals are exceptions, so a refused command's transaction rolls back by itself.
- `Unavailable` keeps the failure it was raised from as its cause, which the request's trace records.
  The call that failed is already logged and timed, `failed`, by `OutsideCalls`. Being a refusal, it
  counts as `refused` in `lume.use_case`, not `failed`: an outage shows in `lume.outside.call`.
- A code is a `const val` string, such as `const val NAME_TOO_LONG = "account.name.too_long"`, so a
  controller can name it in `@Refuses` (see `web/openapi.md`). Each module declares its codes in one
  place, `<Module>Errors`, and they start with the module's key. A refusal takes the string, and
  `ErrorCode` is the value class over it, which refuses a key that isn't lowercase dotted segments.
  Each use case's possible codes are listed in its module's doc.
- `Fields` builds every value type from a request and collects every refusal: `field(name, build)`
  answers the value, or none when `build` threw an `InvalidValue`, which it keeps as that field's
  `FieldError`, on `name.<at>` when the value names the part refused (`name.pt`). `change(name, change, build)` does the same for a `Change`: it keeps `Keep`, builds a
  `Set`'s value, and builds none for a `Clear`, so a value type that needs a value refuses it, such as
  `language.required`, and one that takes none answers `Clear`. `orThrow` throws
  `Invalid` with all of them.
- `ProblemHandler` turns a `Refusal` into a problem details response, built by `Problems.of(refusal)`,
  which `ToolCalls` uses too, so a tool's refusal is the endpoint's (see `mcp/mcp.md`): `status`,
  `title`, `code` and `params`, and `errors` when there are fields. `type` is left out, which RFC 9457
  reads as `about:blank`. `Retry-After` is sent only with a 429, in whole seconds, rounded up: the
  client decides when to retry anything else (see `web/openapi.md`).
- A failure outside Spring MVC, in a filter, never reaches `ProblemHandler`: `RequestBoundary`
  catches it, logs it and answers the same 500, through `Problems.answer`, which `CallFilter` uses
  for its own refusals too.
- `ProblemStamp`, a `ResponseBodyAdvice`, finishes every problem body on its way out with
  `Problems.stamp`: it leaves the `code` on the request, for the request's log line, and adds
  `traceId`, the request's trace id, to a 5xx. `Problems.answer` stamps the problems a filter answers.
- It answers Spring's own failures with the machinery's codes:

  | Failure | Answer |
  |---|---|
  | The body isn't valid JSON | 400 `request.malformed` |
  | A field of the wrong type, or missing | 400 `request.malformed`, each field at fault as `request.field.malformed` |
  | A path or query value of the wrong type, bound alone or into a query object | 400 `request.malformed`, that parameter as `request.field.malformed` |
  | A required query value left out | 400 `request.malformed`, that parameter as `request.field.malformed` |
  | A field the API doesn't know | 422 `request.invalid`, that field as `request.field.unknown` |
  | No such path | 404 `request.route_unknown` |
  | The path, with another method | 405 `request.method_not_allowed`, with `Allow` |
  | A body that isn't JSON by its type | 415 `request.unsupported_type` |
  | Anything else | 500 `server.error`, with no detail sent. `ProblemHandler` leaves the failure on the request, and `RequestBoundary` logs it |

- A field at fault is named by its path in the body: `name`, `items[0].name`.

## The machinery's own codes

Declared in `PlatformErrors`, with no prefix. Every endpoint can answer with them, but the paging
codes, which only a paged endpoint answers, and `server.unavailable`, which only an endpoint that
calls an outside service answers.

| Status | Code | When |
|---|---|---|
| 400 | `request.malformed` | The body isn't valid JSON, or a value isn't of its type |
| 400 | `request.idempotency_key.missing` | A change without its key |
| 400 | `request.idempotency_key.invalid` | A key that isn't a UUID |
| 400 | `command.occurred_at.invalid` | A `Lume-Occurred-At` that can't be read, is in the future, or is more than 7 days old |
| 401 | `auth.required` | No credentials, or a session that ended or doesn't exist |
| 403 | `access.denied` | The actor doesn't hold the permission |
| 403 | `product.off` | The account doesn't have that product on |
| 404 | `request.route_unknown` | No such path |
| 405 | `request.method_not_allowed` | The path exists, but not with that method |
| 409 | `conflict.stale` | The version moved on |
| 409 | `command.in_progress` | The same command is still running |
| 409 | `command.already_done` | Done, but its result was lost, or no longer reads |
| 415 | `request.unsupported_type` | A body that isn't JSON |
| 422 | `request.invalid` | Field errors |
| In `errors` | `request.field.malformed` | A field of the wrong type, or missing, in a 400 |
| In `errors` | `request.field.unknown` | A field the API doesn't know, in a 422 |
| In `errors` | `paging.limit.invalid` | A paged endpoint's `limit` outside 1 to 200, with `min` and `max`, in a 422 |
| In `errors` | `paging.cursor.invalid` | A paged endpoint's `after` that's damaged, or from another sort or other filters, in a 422 |
| 422 | `command.id_reused` | The same key with a different request |
| 429 | `request.too_many` | The caller is over its rate limit, with `retryAfter`: seconds (see `limits/limits.md`) |
| 500 | `server.error` | Anything unexpected, logged, with no detail sent |
| 503 | `server.unavailable` | A service the API needs didn't answer. Only an endpoint that calls one answers it, and lists it in its `@Refuses` |

409 is for the state of what a request targets, 429 for the client's own rate. The API answers 503
itself only with `server.unavailable`; a 502, 503 or 504 without a problem body comes from the proxy
in front of it. The client retries both alike.
