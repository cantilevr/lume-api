# identity: web

The controller, and the request and response types it translates. It builds a command or query, with
`Fields` collecting refusals, and sends it through the dispatcher.

```mermaid
classDiagram
  class IdentityController {
    +POST /identity/sign-in-links
    +POST /identity/sessions
    +DELETE /identity/sessions/current
    +GET /identity/me
    +PATCH /identity/me
  }
  class RequestSignInLinkRequest {
    +String email
  }
  class SignInRequest {
    +String token
  }
  class ChangeMeRequest {
    +Change~String~ language
  }
  class MeResponse {
    +String id
    +String name
    +String email
    +String language
  }
  IdentityController --> Dispatcher
  IdentityController ..> Fields
  IdentityController ..> RequestSignInLinkRequest
  IdentityController ..> SignInRequest
  IdentityController ..> ChangeMeRequest
  IdentityController ..> MeResponse
```

- Signing in answers with the `lume_session` cookie: `HttpOnly`, `Secure`, `SameSite=Lax`, on
  `lume.web.cookie-domain` (`.lumeserve.com` in production; host-only when unset, as locally and in the
  end-to-end tests), for 30 days, with `Path=/`. Signing out clears it (`Max-Age=0`). Both replace any `Set-Cookie` the filter added for an hourly
  refresh on the same request, so the answer sets the cookie once. The controller
  reads the request's `User-Agent` for `SignIn`, empty when it has none, and keeps it out of the spec. A `token` that isn't a token's
  form is refused as `identity.link.invalid`, the same as one no link has.
- Signing in while signed in passes the `PersonActor`'s session as `replacing`, so it ends.
- Signing out takes the session from the `PersonActor`; with no credentials the request is refused
  with a 401, `auth.required`.
- Getting and changing me take the person from the `PersonActor`; with no credentials the request is
  refused with a 401, `auth.required`. Both answer `MeResponse`.
- Every endpoint answers the signed-in person only; none takes a person's id.
- `IdentityValueSchemas` declares the module's one schema as a bean, from the front door's
  `PersonName`, which `account`'s invite also refers to, and `IdentityValueSchemasTest` checks its
  codes against the rules `PersonName` refuses with (see `platform/web/openapi.md`):

  | Value type | Schema | Rules |
  |---|---|---|
  | `PersonName` | `identity.person.name` | `minLength: 1`, `maxLength: 80`, `PersonName.MAX` |
