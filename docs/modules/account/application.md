# account: application

What the use cases call, and what the module offers other modules. Each use case's own classes are
in its file under `use-cases/`.

## The front door

```mermaid
classDiagram
  class AccountApi {
    <<interface>>
    +get(accountId) AccountSummary
    +byAddress(address) AccountId?
    +addressesWith(product, page) Page~AccountAddress~
  }
  class AccountSummary {
    +AccountId id
    +String name
    +String? logoUrl
    +String? whatsapp
    +Set~Module~ products
    +String? address
    +Languages languages
  }
  class AccountAddress {
    +AccountId account
    +String address
  }
  AccountApi ..> AccountSummary
  AccountApi ..> AccountAddress
```

`AccountApi`, `AccountSummary` and `AccountAddress` are what other modules see. `AccountApiImpl`, in `application/api/`,
implements it,
with `platform`'s `ProductGate` and `AccountDirectory`.

`addressesWith(product, page)` answers a page of `AccountAddress`, an account's id and its public
address, for the accounts with that product on that have an address, sorted by address. It's for a
product's public index, such as Cellar's sitemap, and reads `public_address` and `account_product`
`@EveryAccount`, through `AccountReader.addressesWith` and the repository's `addressesWith`. Its
cursor names the product, so a cursor from another product's list is `paging.cursor.invalid`.

`byAddress(address: String)` answers the account with that public address, or none, and runs outside any
account, since its callers, such as Cellar's public endpoints, have none yet. It reads
`account.public_address`, the one table readable across accounts, like `identity`'s `membership`.
It takes the address as typed in the link and reads it through `PublicAddress.parse`, so a
mixed-case address finds its account and an invalid one finds none, never a refusal.

## Services, ports, permissions, errors and the Api's implementation

```mermaid
classDiagram
  class AccountPermissions {
    <<object>>
    OWNERS_INVITE
    PRODUCTS_TURN_ON
    PRODUCTS_TURN_OFF
    ACCOUNTS_LIST
    ACCOUNTS_LIST_MINE
    ACCOUNTS_VIEW
    DETAILS_CHANGE
    LOGO_UPLOAD
    LOGO_CHANGE
    LOGO_REMOVE
    LOGOS_SWEEP
    ADDRESS_CLAIM
    LANGUAGES_CHANGE
    STREAM_OPEN
  }
  class AccountStore {
    <<Transactional>>
    -Clock clock
    +invite(@InAccount id, command, expectsNew) Invited
    +changeDetails(@InAccount id, version, name, whatsapp) Account
    +changeLogo(@InAccount id, version, logo) Account
    +removeLogo(@InAccount id, version) Account
    +claimAddress(@InAccount id, address) Account
    +changeLanguages(@InAccount id, version, languages) Account
    +turnOn(@InAccount id, product)
    +turnOff(@InAccount id, product)
  }
  class AccountReader {
    <<ReadOnly>>
    +get(@InAccount id) Account
    +find(@InAccount id) Account?
    +openIds() List~AccountId~ @EveryAccount
    +openIdsWith(product) List~AccountId~ @EveryAccount
    +accountOwnedBy(email) AccountId? @OutsideAccount
    +idsOf(person) List~AccountId~ @OutsideAccount
    +page(request) Page~Account~ @EveryAccount
    +ownersOf(accounts) Map~AccountId, List~Email~~ @OutsideAccount
    +byAddress(address) AccountId? @OutsideAccount
    +addressesWith(product, request) Page~AccountAddress~ @EveryAccount
  }
  class AccountAccess {
    +permissionsOf(actor, account) Set~Permission~
  }
  class LogoFiles {
    +prepareUpload(account, contentType, size) Upload
    +accept(account, pendingKey) FileKey
    +publicUrl(key) URI
    +unused(account, current) List~FileKey~
    +delete(keys)
  }
  class AccountRepository {
    <<interface>>
    +find(id) Account?
    +lock(id) Account?
    +ids() List~AccountId~
    +page(request) Page~Account~
    +count() Long
    +findByAddress(address) AccountId?
    +addressesWith(product, request) Page~AccountAddress~
    +insert(account)
    +update(account, now) Boolean
  }
  class AccountApiImpl {
    +get(accountId) AccountSummary
    +hasProduct(accountId, product) Boolean
    +openAccounts() List~AccountId~
    +openAccountsWith(product) List~AccountId~
    +byAddress(address) AccountId?
    +addressesWith(product, page) Page~AccountAddress~
  }
  AccountStore --> AccountRepository
  AccountStore --> Clock
  AccountStore --> TransactionLocks
  AccountStore ..> EventPublisher : LanguagesChanged
  AccountStore ..> IdentityApi : accountOwnedBy, inviteOwner
  AccountReader --> AccountRepository
  AccountReader ..> IdentityApi : accountOwnedBy, accountsOf, ownersOf
  AccountAccess ..> PermissionGate : granted
  LogoFiles ..> FileStore
  LogoFiles ..> FileRules
  AccountApiImpl --> AccountReader
  AccountApiImpl ..|> AccountApi
  AccountApiImpl ..|> ProductGate
  AccountApiImpl ..|> AccountDirectory
```

- `accountOwnedBy`, `idsOf` and `ownersOf` are marked `@OutsideAccount`. `openIds` and `page` read the
  account table across every account, so they're marked `@EveryAccount`, which sets `app.admin` (see
  `patterns/tenancy.md`); `page` reads each account's products and languages too, which the policies of
  `account_product` and `account_language` let through for `app.admin`.
- `page` answers the repository's page, with `total` from `count()` only when the request asks.
  `ownersOf` is a transaction of its own: `ListAccounts` calls it after `page`, since an
  `@OutsideAccount` method can't join an `@EveryAccount` transaction.
- `changeDetails` reads the account without a lock, since its command carries the version the person
  saw: a missing account is `account.account.not_found`, another version `conflict.stale`, and an
  update that loses the version to a concurrent change `conflict.stale` too. It writes only when
  something changed, and then answers the account read again, with its raised version.
- `changeLogo` and `removeLogo` read and check the version as `changeDetails` does, and write only
  when the logo changed: removing a logo the account doesn't have writes nothing, but a stale version
  is still refused.
- `LogoFiles` holds the logo's `FileRules`: PNG, JPEG or WebP, up to 2 MB (2097152 bytes).
  `prepareUpload` checks what the app declares, puts a wrong type on the field `contentType` and a
  size over the limit on `size`, and signs a fresh pending key for 10 minutes, with the type's own
  media type (`image/png`), whatever case or spaces were declared, so the upload sends the type a
  browser gives a file; `expiresAt` is the clock's now plus 10 minutes. `accept` refuses, on the
  field `key`, as `account.logo.not_uploaded`, a key that isn't exactly
  `pending/accounts/<this account>/<uuid>`, nothing at the key, and a file replaced between the
  check and the copy; then `wrong_type` or `too_large` from the file itself. It copies the file to
  `accounts/<id>/account/<uuid>.<ext>`, as its real type, and answers that key. A call R2 doesn't
  answer is `Unavailable`, from `R2FileStore`.
- `unused(account, current)` lists the account's prefix, `accounts/<id>/account/`, and answers every
  key there but `current` written a day or more before the clock's now (`KEPT_UNUSED`, by R2's
  modified time). A file copied by a change in progress, or by one that has just failed, is younger
  than that, so it's kept until a later sweep. A logo replaced or removed is swept in the next run,
  since its file is usually older. `delete(keys)` deletes each in turn. Pending files are under
  `pending/`, so never listed here; R2's lifecycle rule deletes them.
- `OpenStream` answers what the controller needs to register the stream with `platform`'s `Streams`:
  the account and the person. Every role holds `STREAM_OPEN`, since anyone using Console in an account
  sees its changes.
- `claimAddress` carries no version: claiming an address states a fact, whatever the account looked
  like. It loads the account with `lock`, as turning a product on does, so a details change in
  between waits instead of making the update lose its version. It writes only when the address
  changed. The repository turns a violation of `public_address_address_key` into
  `account.address.taken`, on the field `address` (see `platform/persistence/persistence.md`).
- `changeLanguages` reads and checks the version as `changeDetails` does, and writes only when the
  languages changed, order included. When it writes, it publishes `LanguagesChanged`, with
  `Subject(Module.ACCOUNT, "account", id)` and the languages removed, none when only the order or an
  added language changed. `cellar` hears it, to unpublish the wines left without a name.
- `get` refuses a missing account with `account.account.not_found`; `find` answers none.
- `AccountPermissions` is an `object`, made a bean by `AccountPermissionsConfig` beside it. The
  admin holds `OWNERS_INVITE`, `PRODUCTS_TURN_ON`, `PRODUCTS_TURN_OFF` and `ACCOUNTS_LIST`; every
  person `ACCOUNTS_LIST_MINE`; the system `LOGOS_SWEEP`; the rest are role permissions. Its `agents`
  is `ACCOUNTS_VIEW` alone.
- `AccountAccess.permissionsOf(actor, account)` takes the loaded `Account`, asks
  `PermissionGate.granted`, then drops each permission whose module is a product the account doesn't
  have on, so what it answers is what the actor can do there now. The use cases pass the caller,
  `CurrentCall`'s actor. For an `AgentActor`, `granted` already answers only what's open to agents, so
  an agent reading the account sees what it, not its person, may do there.
- `AccountApiImpl.hasProduct` reads the account in its own read-only transaction on every request that
  needs the product check. That cost is accepted; there's no cache. An account that doesn't exist has
  no product.
- `AccountApiImpl.openAccountsWith(product)` answers the open accounts with that product on, ordered by
  id, through `openIdsWith(product)`, which reads `account_product` `@EveryAccount`.
- `AccountApiImpl.openAccounts` answers every account through `openIds`, ordered by id. Closing comes
  with its release, and leaves closed accounts out.

## Error codes

`AccountErrors` lives in `domain/error/`, since the value types raise them and the domain imports
nothing from `application/`. `AccountPermissions` is in `application/permission/`, and the views in
`application/view/`.

| Constant | Code | Params |
|---|---|---|
| `ACCOUNT_NOT_FOUND` | `account.account.not_found` | None |
| `NAME_TOO_LONG` | `account.name.too_long` | `max`: 80 |
| `NAME_REQUIRED` | `account.name.required` | None |
| `WHATSAPP_INVALID` | `account.whatsapp.invalid` | None |
| `PRODUCT_REQUIRED` | `account.product.required` | None |
| `PRODUCT_INVALID` | `account.product.invalid` | `product`: the key sent, which isn't a product's |
| `INVITE_IN_PROGRESS` | `account.invite.in_progress` | None |
| `LOGO_WRONG_TYPE` | `account.logo.wrong_type` | `allowed`: the types |
| `LOGO_TOO_LARGE` | `account.logo.too_large` | `max`: 2097152, in bytes |
| `LOGO_NOT_UPLOADED` | `account.logo.not_uploaded` | None |
| `ADDRESS_INVALID` | `account.address.invalid` | None |
| `ADDRESS_RESERVED` | `account.address.reserved` | None |
| `ADDRESS_TAKEN` | `account.address.taken` | None |

## Views

The views several use cases answer with.

```mermaid
classDiagram
  class AccountView {
    +AccountId id
    +String name
    +String? logoUrl
    +String? whatsapp
    +Set~Module~ products
    +String? address
    +Languages languages
    +Set~Permission~ permissions
    +Long version
  }
  class AdminAccountView {
    +AccountId id
    +String name
    +List~Email~ owners
    +Set~Module~ products
    +Instant openedAt
  }
```
