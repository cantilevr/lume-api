# Patterns

The patterns every module follows. A module's own classes and flows are in its doc under `modules/`.

## Modules

The API is one Spring Modulith application, made of modules:

- One module per product (`cellar`, `menu`, `team` and the rest), named after its document in
  `lume-backlog`.
- Three platform modules every product needs: `identity` (who signs in), `account` (the customer and
  its products) and `notification` (the messages sent to people).
- `shared`: what every module needs and no module owns: the ids (`AccountId`, `PersonId`,
  `VenueId`), `Money`, `Language`, the API's error type, and the machinery every use case runs in. It
  holds no product's rules and depends on no module.

### Between modules

- A module shows the others two things: its `Api` interface, whose functions return types made for
  their callers, and its events. Everything else is hidden, and Spring Modulith's test fails if
  anything reaches past them.
- Modules depend on each other one way, with no cycles.
- A module links to another's data by id only.
- A use case calls another module's `Api` directly.
- Each module's tables are in its own Postgres schema, named after it. Foreign keys stay inside a
  schema. jOOQ generates each schema's classes into its own module, and Konsist checks that no module
  uses another's.

### Inside a module

```
<module>/
  <Module>Api.kt           the functions other modules may call
  events/                  the events it publishes
  internal/
    core/
      domain/              entities, value types, and domain services when a rule spans entities
      application/
        command/           use cases that change something
        query/             use cases that only read
        port/              the interfaces the use cases need: repositories, outside services, events
    adapter/
      web/                 controllers
      event/               listeners for other modules' events
      persistence/         jOOQ, implementing the repositories
      <service>/           one per outside service, such as resend/
```

- **The domain** is pure Kotlin. Entities and value types check their own rules and change their own
  state. A domain service is a rule over several entities that belongs to none of them, such as
  placing a booking on a table. It takes them as arguments and calls nothing.
- **A use case** is one class with one function, taking its own command or query object. It loads
  through ports, lets the domain decide, saves through ports, and publishes its events through the
  `EventPublisher` port.
- **Adapters** connect the core to the outside. Controllers and listeners call use cases. Persistence
  and outside services implement the ports.
- Konsist checks the direction:
  - the domain imports nothing from `application/` or `adapter/`;
  - the core imports neither Spring web nor jOOQ;
  - only adapters import the adapter libraries.

## Requests

Spring MVC, on virtual threads: code is written plainly, and a request that waits, on the database or
on an open stream, costs almost nothing while it does.

### Paths

- A path names the account, the venue where something belongs to one, then the product, then what:
  `/accounts/{accountId}/cellar/wines`, `/accounts/{accountId}/venues/{venueId}/floor/tables`.
- The platform modules follow the same rule: `/accounts/{accountId}` is `account`'s own, and signing
  in is under `/identity/...`.
- Admin endpoints, called by `lume-cli` only, are under `/admin/...`, in their own OpenAPI group.
- Paths carry no version. A change only adds; oasdiff fails CI on a change that would break a caller.
  When something must change shape, the new form is added next to the old, the apps move to it, and
  the old one is removed once no app version in use calls it.

### Bodies and headers

- A body is the request itself, with no envelope around it. What describes the command, rather than
  the thing asked for, goes in headers (see Commands).
- The one exception is the offline sync endpoint, designed with the POS release.

### Errors

- The API answers with codes, never sentences; each app has its own text for each code, in Portuguese
  and English.
- An error is a problem details response (RFC 9457) with a `code` and its `params`. Invalid input
  adds an `errors` list, one entry per field:

  ```json
  {
    "status": 422,
    "title": "Invalid request",
    "code": "request.invalid",
    "errors": [
      {"field": "name", "code": "account.name.too_long", "params": {"max": 80}},
      {"field": "whatsapp", "code": "account.whatsapp.invalid", "params": {}}
    ]
  }
  ```

- Codes are named `<module>.<thing>.<problem>`. `title` is for developers and never shown.
- The status says what the app does next:

  | Status | Means |
  |---|---|
  | 401 | Sign in again |
  | 403 | Not allowed |
  | 404 | Not found |
  | 409 | Changed by someone else since it was read |
  | 422 | Refused: the `code`, or the `errors` per field |
  | 429, 503 | Try again later, after `Retry-After` |

- The rules about input live in the domain only. The web adapter builds every value type from the
  request, collects every refusal, and answers with all of them.
