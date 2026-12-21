# identity: web

The controllers, and the request and response types they translate. It builds a command or query, with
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
    +UUID? authorization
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
- Asking for a sign-in link takes an optional `authorization`, the pending authorization Console's
  connect page was answering, which the controller passes on as an `AuthorizationId`. One that isn't a
  UUID is malformed, refused before the command is sent.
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

## OAuth and agents

```mermaid
classDiagram
  class AgentController {
    +GET /identity/authorizations/{id}
    +POST /identity/authorizations/{id}/denial
    +POST /accounts/{accountId}/identity/agents
    +GET /accounts/{accountId}/identity/agents
    +DELETE /accounts/{accountId}/identity/agents/{connectionId}
  }
  class OAuthController {
    +GET /oauth/authorize
    +POST /oauth/register
    +POST /oauth/token
    +POST /oauth/revoke
  }
  class OAuthMetadataController {
    +GET /.well-known/oauth-authorization-server
    +GET /.well-known/oauth-protected-resource/mcp
  }
  class OAuthErrors {
    <<object>>
    +ofRegistration(invalid) OAuthError
    +MALFORMED_REGISTRATION OAuthError
    +TOO_MANY OAuthError
  }
  class OAuthErrorHandler {
    <<RestControllerAdvice, OAuthController only>>
  }
  class OAuthError {
    +Int status
    +String error
    +String? description
  }
  class AuthorizationResponse {
    +String id
    +String clientName
    +String clientId
    +String clientKind
    +String redirectHost
    +Instant expiresAt
  }
  class AllowAuthorizationRequest {
    +String authorization
  }
  class RedirectResponse {
    +String redirectTo
  }
  class AgentResponse {
    +String id
    +String clientName
    +String redirectHost
    +String personId
    +String personName
    +Instant connectedAt
    +Instant lastUsedAt
  }
  class ClientRegistrationRequest {
    +String? client_name
    +List~String~ redirect_uris
    +String? token_endpoint_auth_method
    +List~String~? grant_types
    +List~String~? response_types
  }
  class ClientRegistrationResponse {
    +String client_id
    +Long client_id_issued_at
    +String client_name
    +List~String~ redirect_uris
    +String token_endpoint_auth_method
    +List~String~ grant_types
    +List~String~ response_types
  }
  class TokenResponse {
    +String access_token
    +String token_type
    +Long expires_in
    +String refresh_token
  }
  class AuthorizationServerMetadata {
    +String issuer
    +String authorization_endpoint
    +String token_endpoint
    +String registration_endpoint
    +String revocation_endpoint
    +List~String~ response_types_supported
    +List~String~ grant_types_supported
    +List~String~ code_challenge_methods_supported
    +List~String~ token_endpoint_auth_methods_supported
    +List~String~ revocation_endpoint_auth_methods_supported
    +Boolean client_id_metadata_document_supported
    +Boolean authorization_response_iss_parameter_supported
  }
  class ProtectedResourceMetadata {
    +String resource
    +List~String~ authorization_servers
    +List~String~ bearer_methods_supported
    +String resource_name
  }
  AgentController --> Dispatcher
  OAuthController --> Dispatcher
  OAuthErrorHandler ..> OAuthErrors
  OAuthErrorHandler --> ProblemHandler
  OAuthErrors ..> OAuthError
  OAuthController ..> OAuthIssuer
  OAuthMetadataController ..> OAuthIssuer
  OAuthMetadataController ..> AuthorizationServerMetadata
  OAuthMetadataController ..> ProtectedResourceMetadata
  AgentController ..> AuthorizationResponse
  AgentController ..> AllowAuthorizationRequest
  AgentController ..> RedirectResponse
  AgentController ..> AgentResponse
  OAuthController ..> ClientRegistrationRequest
  OAuthController ..> ClientRegistrationResponse
  OAuthController ..> TokenResponse
```

- `AgentController` is Console's side, an ordinary part of the API: problem details, the session
  cookie, the public spec, and `Idempotency-Key` on its commands. Connecting and disconnecting name
  their account and are claimed; the denial is outside any account, and isn't.
- `OAuthController` and `OAuthMetadataController` are the agents' side, on the agents' chain (see
  `security.md`). They follow OAuth's RFCs, not `patterns/requests.md`: form-encoded bodies where
  OAuth sends them, snake_case JSON, `Cache-Control: no-store` (which the security headers already
  set), and OAuth's errors, `{"error": "...", "error_description": "..."}`, instead of problem
  details. They're kept out of the public spec (`@Hidden`), since no generated client calls them.
  Their commands carry no `Idempotency-Key`: none names an account, so none is claimed.
- `OAuthIssuer`, in `application/service/` since the use cases that answer the agent read it too,
  reads `lume.oauth.issuer` (`https://api.lumeserve.com`), the issuer and the base of
  every address the metadata names, and `lume.oauth.connect-url`
  (`https://console.lumeserve.com/connect`). `resource` is the issuer and `/mcp`; `resourceMetadata` is the issuer and
  `RESOURCE_METADATA_PATH`, `/.well-known/oauth-protected-resource/mcp`, the protected resource's
  metadata, where `OAuthMetadataController` serves it and `BearerChallenge` points agents. The API doesn't start
  unless both are absolute `https` URLs with no query or fragment (or `http` on a loopback host, for
  the tests), and the issuer has no path, not even `/`: the metadata is served at the root's
  `/.well-known/...`, where RFC 8414 and RFC 9728 look only for an issuer with no path, and every
  address it names is the issuer and a path.

### The authorization server's metadata

`GET /.well-known/oauth-authorization-server` answers (RFC 8414):

| Field | Value |
|---|---|
| `issuer` | The issuer |
| `authorization_endpoint` | `<issuer>/oauth/authorize` |
| `token_endpoint` | `<issuer>/oauth/token` |
| `registration_endpoint` | `<issuer>/oauth/register` |
| `revocation_endpoint` | `<issuer>/oauth/revoke` |
| `response_types_supported` | `["code"]` |
| `grant_types_supported` | `["authorization_code", "refresh_token"]` |
| `code_challenge_methods_supported` | `["S256"]` |
| `token_endpoint_auth_methods_supported` | `["none"]` |
| `revocation_endpoint_auth_methods_supported` | `["none"]` |
| `client_id_metadata_document_supported` | `true` |
| `authorization_response_iss_parameter_supported` | `true` |

`GET /.well-known/oauth-protected-resource/mcp` answers (RFC 9728): `resource`, the resource,
`<issuer>/mcp`, which matches the address it describes; `authorization_servers`, `[issuer]`;
`bearer_methods_supported`, `["header"]`; `resource_name`, `lume`. There's no document at the root,
`/.well-known/oauth-protected-resource`, since `/mcp` is the API's only protected resource for
agents, and a root document would name a resource that isn't its address. Neither metadata answer
is a use case: both are fixed values from settings, built once when the controller is, served to
anyone, with `Cache-Control: no-store` like every answer. So their endpoints carry no `@Sends`, which
the rule allows on a `@Hidden` controller (see `platform/web/openapi.md`).

### OAuth's errors

`OAuthErrors` maps the use cases' refusals to OAuth's errors, and `OAuthErrorHandler`, an advice on
`OAuthController` only, ahead of `ProblemHandler`, answers them as `OAuthError`, setting the request
line's refusal code as `Problems.stamp` does. A refusal it doesn't map is answered by `ProblemHandler`,
which it calls. An `InvalidValue` a value type throws, such as `CodeVerifier.of`'s, is answered as the
`Refused` with its code and params.
Each mapping comes with the endpoint that needs it. The machinery's own refusals keep their meaning:

| Refusal | Status | `error` |
|---|---|---|
| `identity.oauth_code.invalid` | 400 | `invalid_grant` |
| `identity.oauth_token.invalid` | 400 | `invalid_grant` |
| `identity.oauth_client.unknown`, at the token endpoint: a `client_id` no client has | 401 | `invalid_client` |
| A known client that isn't the code's or the token's | 400 | `invalid_grant`, as `identity.oauth_code.invalid` or `identity.oauth_token.invalid` |
| `identity.oauth_request.invalid` | 400 | `invalid_request`, with the parameter in `error_description` |
| `identity.oauth_request.resource_invalid` | 400 | `invalid_target` |
| `identity.oauth_request.grant_type_unsupported`: a `grant_type` other than the two | 400 | `unsupported_grant_type` |
| `identity.oauth_client.redirect_invalid`, at registration, when every refused field is a redirect URI | 400 | `invalid_redirect_uri`, with the code in `error_description` |
| Any other refusal of a registration's fields, a redirect URI's with them | 400 | `invalid_client_metadata`, with the codes in `error_description`, each once, separated by spaces |
| A registration's body that isn't JSON, sent with another `Content-Type` or none, or a field of the wrong type | 400 | `invalid_client_metadata`, `request.malformed` |
| `TryLater`, any limit on `/oauth/...`: the client registrations', a connection's refreshes or the anonymous one | 429 | `temporarily_unavailable`, with `Retry-After` |
| `Unavailable` | 503 | `temporarily_unavailable` |

At `/oauth/authorize` nothing is answered as JSON: every answer is a redirect (see
[Start an authorization](use-cases/start-authorization.md)). An answer sent to the
agent's redirect URI keeps any query the URI already has and adds its parameters with `&`
(`RedirectUri.withQuery`; an error through `withError`). The controller reads the query as a
multi-value map, passing each parameter's first value and the names of those sent more than once (`duplicated`), and answers 302
with `Location`: the connect page with `authorization` or `error`, or the redirect URI with `error`,
`state` when there is one, and `iss`, the issuer.

- For Console's design: the connect page answers whether an agent may act as the person, so Console
  must forbid framing it (`frame-ancestors 'none'`), or a page could frame it and trick the click.

- The token endpoint takes `application/x-www-form-urlencoded` only: `grant_type`, and for a code
  `code`, `redirect_uri`, `client_id`, `code_verifier` and, if sent, `resource`; for a refresh
  `refresh_token`, `client_id` and, if sent, `resource`. A `scope` is ignored: lume issues no scopes,
  and an agent holds what its person's role grants among the permissions open to agents. Any
  parameter sent twice, an ignored one included, is `invalid_request` naming it (RFC 6749, 3.2), and
  one sent empty is as one not sent. A parameter in the URL's query is `invalid_request` too,
  naming it: the servlet would merge it with the body's. Every parameter is required before the code's
  form is read. Like registration, it declares no `consumes`: a body of another
  type carries no parameters, and is `invalid_request` for its missing `grant_type`.
- The token endpoint answers `TokenResponse`: `token_type` `Bearer`, `expires_in` 3600.
- Registration takes JSON (RFC 7591); it declares no `consumes`, so a body of another type reaches
  the controller and is answered as OAuth's `invalid_client_metadata`, not a 415 problem. `token_endpoint_auth_method` must be `none` or absent,
  `grant_types` within `authorization_code` and `refresh_token`, `response_types` within `code`;
  every other field is ignored (`ClientRegistrationRequest` ignores unknown fields, unlike the API's
  other requests), and reads its text fields with `StrictText`, which refuses a number or a boolean
  where text belongs, as `request.malformed`, instead of Jackson's coercing it. A blank `client_name`
  is as none. It answers 201, `ClientRegistrationResponse`,
  with no secret: `client_id_issued_at` in epoch seconds, `none`, and lume's two grant types and
  `code`, whatever the request sent. It reads the caller's address with `ClientAddress.of` for the
  command. The values lume offers, `none`, the two grant types and `code`, are
  `ClientRegistrationResponse`'s, which `AuthorizationServerMetadata` also names, so the metadata and
  registration can't disagree.
- Revocation takes `token` and `client_id`, form-encoded, and answers 200 with no body whatever the
  token was (RFC 7009, 2.2). Like the token endpoint, it refuses any parameter in the URL's query, so
  a token's secret never sits in a URL.
