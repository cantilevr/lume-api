# The OpenAPI spec

springdoc generates the spec from the controllers, and the typed clients are generated from the spec.

| Shape | In the spec |
|---|---|
| A `Change` field | Optional and nullable: left out, or sent as `null` |
| A page | `{items, next, total}`, one schema per item type, such as `AccountResponsePage` |
| A response field that may be empty | Required and nullable: always present, possibly `null` |
| Admin endpoints | Their own group, generated into the admin client only |

- Each controller method lists the codes it can refuse with, `@Refuses(NAME_TOO_LONG, NAME_REQUIRED,
  ...)`, matching its use case's file. A springdoc customiser writes them into that endpoint's error
  responses as an enum, so clients get a typed list of each call's refusals. The machinery's own codes
  are added to every endpoint.
