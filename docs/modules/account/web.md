# account: web

The controllers, and the request and response types they translate. Each controller builds a command or
query, with `Fields` collecting refusals, and sends it through the dispatcher.

```mermaid
classDiagram
  class AccountController {
    +GET /accounts
    +GET /accounts/[accountId]
    +PATCH /accounts/[accountId]
    +POST /accounts/[accountId]/logo/upload
    +PUT /accounts/[accountId]/logo
    +DELETE /accounts/[accountId]/logo
    +PUT /accounts/[accountId]/address
    +PUT /accounts/[accountId]/languages
    +GET /accounts/[accountId]/stream
  }
  class AdminAccountController {
    +POST /admin/invites
    +PUT /admin/accounts/[accountId]/products/[product]
    +DELETE /admin/accounts/[accountId]/products/[product]
    +GET /admin/accounts
  }
  class InviteRequest {
    +InvitePerson person
    +InviteAccount? account
  }
  class InvitePerson {
    +String email
    +String? name
    +String? language
  }
  class InviteAccount {
    +String? name
    +List~String~? products
  }
  InviteRequest --> InvitePerson
  InviteRequest --> InviteAccount
  class ChangeAccountDetailsRequest {
    +Long version
    +Change~String~ name
    +Change~String?~ whatsapp
  }
  class PrepareLogoUploadRequest {
    +String contentType
    +Long size
  }
  class ChangeLogoRequest {
    +Long version
    +String key
  }
  class ClaimAddressRequest {
    +String address
  }
  class ChangeLanguagesRequest {
    +Long version
    +List~String~ languages
  }
  class AccountResponse {
    +String id
    +String name
    +String? logoUrl
    +String? whatsapp
    +String? address
    +List~String~ products
    +List~String~ languages
    +List~String~ permissions
    +Long version
  }
  class AdminAccountResponse {
    +String id
    +String name
    +List~String~ owners
    +List~String~ products
    +Instant openedAt
  }
  class InvitedResponse {
    +String account
    +Boolean created
    +List~String~ products
  }
  class UploadResponse {
    <<platform web>>
    +String url
    +String key
    +Instant expiresAt
  }
  class PageResponse~T~ {
    <<platform>>
    +List~T~ items
    +String? next
    +Long? total
  }
  AccountController --> Dispatcher
  AdminAccountController --> Dispatcher
  AccountController ..> Fields
  AdminAccountController ..> Fields
  AccountController ..> ChangeAccountDetailsRequest
  AccountController ..> PrepareLogoUploadRequest
  AccountController ..> ChangeLogoRequest
  AccountController ..> AccountResponse
  AccountController ..> UploadResponse
  AccountController ..> PageResponse
  AdminAccountController ..> InviteRequest
  AdminAccountController ..> InvitedResponse
  AdminAccountController ..> AdminAccountResponse
  AdminAccountController ..> PageResponse
```

- `UploadResponse` is in `platform`'s web adapter, since `cellar` answers it too, and the spec has the
  one schema.

`RemoveLogo` takes its version from the query string, so it has no request type.

- `PUT /accounts/{accountId}/address` takes `ClaimAddressRequest`, whose `address` refers to
  `account.address` in the spec, and answers 200 with `AccountResponse`.
- `PUT /accounts/{accountId}/languages` takes `ChangeLanguagesRequest`, whose `languages` refers to
  `languages` in the spec, and answers 200 with `AccountResponse`.
  Each item is built with `Language.of` at `languages[i]`, a blank one `language.invalid`, since the
  endpoint never answers `language.required`; the list's own codes, `languages.required` and
  `languages.duplicate`, are checked only when every item is a language, as the clients' Zod schema
  does.
- `GET /accounts/{accountId}/stream` answers `text/event-stream`, described in the spec as a string of
  that media type, so the client doesn't try to read it as JSON (see `platform/live/streams.md`).

- `PrepareLogoUploadRequest`'s `contentType` refers to `account.logo.content_type`, and `size` to
  `account.logo.size`, built by `AccountValueSchemas` from `LogoFiles`' rules. Each names its code,
  `account.logo.wrong_type` or `too_large`, so the client refuses as the API does (see
  `platform/web/openapi.md`). `ChangeLogoRequest`'s `key` is plain text.
- `PUT /accounts/{accountId}/logo` lists `server.unavailable` among its codes, since it calls R2.
- `GET /accounts` answers `PageResponse<AccountResponse>`, `AccountResponsePage` in the spec, from
  `?after=` and `?limit=` through `PageRequest.of` (see `platform/web/paging.md`).
- `GET /admin/accounts` answers `PageResponse<AdminAccountResponse>`, `AdminAccountResponsePage` in
  the admin spec, from `?after=`, `?limit=` and `?count=` through `PageRequest.of`. Its `owners` are
  emails, each referring to the spec's `email`; its `products` keys, sorted, each referring to
  `account.product`.
- `AccountResponse` sends `languages` as their keys, in the account's order, the first its main one.
- `AccountResponse` sends `products` as their keys and `permissions` as theirs, each sorted; its
  `permissions` refer to the spec's `Permission` enum.

- A request field built from a value type refers to its schema in the spec (`@field:Schema(ref = ...)`),
  so the generated client checks it as the API does (see `platform/web/openapi.md`).
  `AccountValueSchemas` declares the module's schemas as beans, from the domain's rules, and
  `AccountValueSchemasTest` checks their codes against the rules the domain refuses with:

  | Value type | Schema | Rules |
  |---|---|---|
  | `AccountName` | `account.name` | `minLength: 1`, `maxLength: 80`, `AccountName.MAX` |
  | `Products`, a product's key | `account.product` | `enum`: every product's key, `Products.keys`, in `Module`'s order |
  | `PhoneNumber`, as an account's WhatsApp contact | `account.whatsapp` | `pattern`: international form, `PhoneNumber.SPEC_PATTERN`, spaces allowed |
  | `PublicAddress` | `account.address` | `minLength: 3`, `maxLength: 40`, `PublicAddress.MIN` and `MAX`; `pattern`: letters, digits and single hyphens, `PublicAddress.SPEC_PATTERN`: the same rule with uppercase and surrounding spaces allowed, since the API trims and lowercases; every code `account.address.invalid`, in `x-codes`. Being reserved or taken is the API's alone |
  | A logo's declared type, `LogoFiles`' rules | `account.logo.content_type` | `enum: [image/png, image/jpeg, image/webp]`; codes `required` and `invalid`: `account.logo.wrong_type` |
  | A logo's declared size, `LogoFiles`' rules | `account.logo.size` | `integer`, `maximum: 2097152`; code `too_large`: `account.logo.too_large` |
- `ChangeAccountDetailsRequest`'s `whatsapp` is a `Change<String?>`, so the spec marks it nullable and
  `Fields.change` lets it be cleared; `name` is a `Change<String>`, so `null` is refused there as
  `account.name.required`.
- The products endpoints' `{product}` is built with `Products.of` too, refused as the field `product`,
  and refers to `account.product` in the spec.
- `account.products[i]` is built with `Products.of`, which refuses a key that isn't a product's with
  `account.product.invalid`, naming it as `product`. Each item refers to `account.product`, so the
  client has the products' keys as a type.
- The admin controller's endpoints are in the admin spec, `openapi-admin.json` (see
  `platform/web/openapi.md`).
