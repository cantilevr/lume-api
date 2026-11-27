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
  end-to-end tests), for 30 days. Signing out clears it. The controller reads the request's user agent for
  `SignIn`.
- Every endpoint answers the signed-in person only; none takes a person's id.
