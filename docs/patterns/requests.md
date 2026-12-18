# Requests

What the apps send the API and what they get back: paths, bodies, headers and errors.

Spring MVC, on virtual threads: code is written plainly, and a request that waits, on the database or
on an open stream, costs almost nothing while it does.

## Paths

- A path names the account, the venue where something belongs to one, then the product, then what:
  `/accounts/{accountId}/cellar/wines`, `/accounts/{accountId}/venues/{venueId}/floor/tables`.
- The base modules follow the same rule: `/accounts/{accountId}` is `account`'s own, and signing
  in is under `/identity/...`.
- Admin endpoints, called only by the admin client, are under `/admin/...`, in their own OpenAPI group.
- What agents call is outside this pattern's paths: the MCP server at `/mcp` (see `agents.md`), and
  `identity`'s OAuth endpoints at `/oauth/...` and `/.well-known/...`, whose paths the standards set.
- Paths carry no version. A change only adds; oasdiff fails CI on a change that would break a caller.
  When something must change shape, the new form is added next to the old, the apps move to it, and
  the old one is removed once no app version in use calls it.

## Bodies and headers

- A body is the request itself, with no envelope around it. What describes the command, rather than
  the thing asked for, goes in headers (see `commands.md`).
- The one exception is the offline sync endpoint, designed with the POS release.
- Every response carries `Lume-Trace-Id`, its trace's id, which clients show when something goes
  wrong (see `tracing.md`). A 5xx's problem body also carries it, as `traceId`.

## Changes

- A request that changes some fields of something is a `PATCH`, with a body following JSON Merge Patch
  (RFC 7396): a missing field keeps its value, a value sets it, and `null` clears it. The body is
  accepted as `application/merge-patch+json` or plain `application/json`.
- Each updatable field of a request type is a `Change<T>`, from `platform`: `Keep`, `Set(value)` or
  `Clear`. Jackson turns a missing field into `Keep` and `null` into `Clear`, configured once.
- `Fields` builds a `Change` through the field's value type, so its rules run on whatever is set.
- A field that can't be empty can't be cleared: `null` there is refused, such as
  `account.name.required`.
- The domain never sees a `Change`. The service resolves each one against the current value before
  calling the entity.
- A patch that changes nothing still checks the `version`, answers with the current state, and
  writes nothing.
- A `DELETE` that needs a version takes it in the query string, `?version=7`, since some proxies drop
  a `DELETE`'s body.

## Errors

- The API answers with codes, never sentences; each app has its own text for each code, in Portuguese
  and English.
- An error is a problem details response (RFC 9457) with a `code` and its `params`. Invalid input
  adds an `errors` list, one entry per field:

  ```json
  {
    "status": 422,
    "title": "Unprocessable Content",
    "code": "request.invalid",
    "errors": [
      {"field": "name", "code": "account.name.too_long", "params": {"max": 80}},
      {"field": "whatsapp", "code": "account.whatsapp.invalid", "params": {}}
    ]
  }
  ```

- The answers that aren't problem details are CORS's 403 to a request from another origin, which a
  browser doesn't let the page read (`modules/identity/security.md`); the OAuth endpoints'
  (`/oauth/...`), which answer OAuth's own errors, `{"error": "...", "error_description": "..."}`
  (RFC 6749), since that's what every OAuth client reads; and `/mcp`'s, which answers in MCP's JSON-RPC,
  a refusal being a tool result that carries the problem details (see
  `modules/platform/mcp/mcp.md`).
- Codes are named `<module>.<thing>.<problem>`. `title` is the status's name, for developers, and
  never shown.
- The status says what the app does next:

  | Status | Means |
  |---|---|
  | 401 | Sign in again |
  | 403 | Not allowed |
  | 404 | Not found |
  | 409 | A conflict: changed since it was read, or the command is still running or already done. The `code` says which |
  | 422 | Refused: the `code`, or the `errors` per field |
  | 429 | Too soon, or too many: try again after `Retry-After` |
  | 502, 503, 504 | The proxy in front of the API had no answer from it, or the API had none from a service it needs (503 `server.unavailable`); the client retries |

- The rules about input live in the domain only. The web adapter builds every value type from the
  request, collects every refusal, and answers with all of them.

## Rate limits

- Every caller has a limit on how many calls it makes: a person's count against the person, an
  agent's against its account, all of that account's agents together, and an anonymous caller's
  against its address. Over it, the
  API answers 429 `request.too_many`, with `Retry-After`, without running the request (see
  `modules/platform/limits/limits.md`).
- The limits are settings, set high enough that a person using Console never meets them: they're there
  for loops and floods, not for ordinary use.

## Origins

- Console's origin is the only one a browser may call the API from, with the session cookie (see
  `modules/identity/security.md`).
- The agents' paths, `/mcp`, `/oauth/token`, `/oauth/register`, `/oauth/revoke` and `/.well-known/...`,
  accept any origin, without credentials: an agent's client may run in a browser, and it sends a
  Bearer token, never a cookie. `/oauth/authorize` is a page the browser opens, not a call, so it needs
  no CORS.
