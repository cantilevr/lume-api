# The OpenAPI spec

springdoc generates the spec from the controllers, and the typed clients are generated from the spec.

- The spec is two springdoc groups (`SpecGroups`), each committed as its own file (see
  `patterns/testing.md`), and each client is built from its file:

  | Group | Paths | Committed as | Client |
  |---|---|---|---|
  | `public` | Everything but `/admin/**` | `openapi.json` | `@cantilevr/lume-api-client` |
  | `admin` | `/admin/**` | `openapi-admin.json` | `@cantilevr/lume-api-admin-client` |

  springdoc serves them at `/v3/api-docs/public` and `/v3/api-docs/admin` only in the tests;
  production doesn't serve them. The customisers below are springdoc's global ones, so they run for
  both groups.
- Its `info` and `servers` are fixed, `lume API` and `https://api.lumeserve.com`, so the file doesn't
  change with the port a test runs on.

| Shape | In the spec |
|---|---|
| A `Change` field | Optional, with its value's schema; nullable only when it can be cleared (`Change<String?>`), since the generated clients would otherwise accept a `null` the API refuses |
| A `Money` field | A `$ref` to `money`, the value schema, written by `MoneySchemas`, a `ModelConverter` in `platform/web`, so springdoc doesn't add a `Money` schema of its own; a field whose money has a rule of its own refers to its own schema instead, as an offer's price does `listing.offer.price` |
| A page | `{items, next, total}`, one schema per item type, such as `AccountResponsePage`, named by `PageSchemas` (see `paging.md`) |
| A response field that may be empty | Required and nullable: always present, possibly `null`. Kotlin's `?` makes it nullable; `@field:Schema(requiredMode = REQUIRED)` makes it required |
| Admin endpoints | Their own group and file, generated into the admin client only |

- Each value type has its own schema in the spec, named after its codes' prefix, with its rules; a
  request field built from it refers to it. A `ValueSchema`, in `platform/web`, describes a value
  type for the spec: each is a Spring bean, built in the web layer from the domain's own rules (such
  as `AccountName.MAX`), `shared`'s declared by `platform` and each module's by that module's
  `*ValueSchemas`, and a springdoc customiser writes every one into the spec. A `ValueSchema` is
  one of four kinds: `Text`, `Number`, `ListOf`, whose items refer to another value type's schema,
  with its `maxItems`, and a `minItems` and `uniqueItems` only when it has them, and
  `Fields`, an object whose fields are value types of their own, every one required: each field is its
  own schema, `<schema>.<field>`, which the object's property refers to, so the clients find its
  rules and codes as they find any value type's. The domain knows nothing
  of the spec. springdoc keeps these schemas even before an endpoint refers to them:

  | Value type | Schema | Rules |
  |---|---|---|
  | `AccountName` | `account.name` | `minLength: 1`, `maxLength: 80` |
  | `PersonName` | `identity.person.name` | `minLength: 1`, `maxLength: 80` |
  | `Email` | `email` | `format: email`, `maxLength: 254` |
  | `Language` | `language` | `enum: [pt, en]` |
  | `Languages` | `languages` | `array` of `language`, `minItems: 1`, `maxItems: 2`, `uniqueItems: true`; codes `languages.required` and `languages.duplicate` |
  | `Products`, a product's key | `account.product` | `enum`: every product's key, in `Module`'s order |
  | `PhoneNumber`, as an account's WhatsApp contact | `account.whatsapp` | `pattern`: international form, as `PhoneNumber` defines it, spaces allowed |
  | `PublicAddress` | `account.address` | `pattern`: 3 to 40 letters, digits and single hyphens, surrounding spaces allowed; every code `account.address.invalid` |
  | `Money` | `money`, its fields `money.cents` and `money.currency` | `cents`: `integer`, `int64`; `currency`: `enum: [EUR]`; both required, and either missing, or another currency, is `request.field.malformed` in `x-codes`, as the API answers it when reading the JSON. `ValueSchemas.moneyOf` builds it, and any money with a rule of its own |
  | A logo's declared type, `LogoFiles`' rules | `account.logo.content_type` | `enum: [image/png, image/jpeg, image/webp]`; codes `required` and `invalid`: `account.logo.wrong_type` |
  | A logo's declared size, `LogoFiles`' rules | `account.logo.size` | `integer`, `maximum: 2097152`; code `too_large`: `account.logo.too_large` |
  | A listing's name, description and offer label, `listing`'s `TranslatedText` | `listing.name`, `listing.description`, `listing.label` | `maxLength`: 120, 2000, 80 |
  | An offer's units | `listing.offer.units` | `integer`, `minimum: 1`; code `too_small`: `listing.offer.units_invalid` |
  | An offer's volume in millilitres, `listing`'s `Quantity` | `listing.offer.volume` | `integer`, `minimum: 1`; code `too_small`: `listing.quantity.invalid` |
  | An offer's price, `Money` above zero | `listing.offer.price`, its fields `listing.offer.price.cents` and `listing.offer.price.currency` | `money`'s, with `cents` at `minimum: 1`; code `too_small`: `listing.offer.price_invalid` |
  | A wine's `Producer` and `Region` | `cellar.producer`, `cellar.region` | `maxLength: 120` |
  | A wine's `Grape` | `cellar.grape` | `minLength: 1`, `maxLength: 120` |
  | A wine's `Grapes` | `cellar.grapes` | `array` of `cellar.grape`, `maxItems: 10` |
  | A wine's `Vintage` | `cellar.vintage` | `integer`, `minimum: 1800`, its maximum, this year, the API's alone; code `too_small`: `cellar.vintage.invalid` |
  | A wine's `Alcohol`, in tenths of a percent | `cellar.alcohol` | `integer`, `minimum: 0`, `maximum: 250`; codes `too_small` and `too_large`: `cellar.alcohol.invalid` |

- A value type's codes follow from its schema's name and the rule broken, so a client knows the code
  without asking; a test checks every value type's codes against this table:

  | Rule broken | Code |
  |---|---|
  | `required`, or `minLength: 1` once trimmed | `<schema>.required` |
  | `maxLength` | `<schema>.too_long` |
  | `maximum`, of a number | `<schema>.too_large` |
  | `minimum`, of a number | `<schema>.too_small` |
  | `minLength` above 1 | `<schema>.too_short` |
  | `format`, `pattern` or `enum` | `<schema>.invalid` |
  | `minItems: 1`, of a list | `<schema>.required` |
  | `maxItems`, of a list | `<schema>.too_many` |
  | `uniqueItems`, of a list | `<schema>.duplicate` |

  Of the list rows, the clients' `codeOf` reads `minItems: 1`, as `<schema>.required`, and
  `maxItems`, as `<schema>.too_many`: Orval's Zod schemas don't check `uniqueItems`, so `duplicate`
  is the API's alone for now.

- A schema may name its own code for a rule, when the module's code says more than the rule's: its
  `ValueSchema`'s `codes`, by the rule's name as in the table (`required`, `too_short`,
  `too_long`, `too_large`, `too_small`, `invalid`, `duplicate`, `too_many`; `ValueRules`), written into the spec
  as `x-codes`. The logo's schemas do,
  since the same codes refuse the file itself, on `key`, where no schema applies. A number's schema
  is an `integer`, `int64`, with its `minimum` and `maximum`. A rule that moves with time, such as a
  vintage being no later than this year, stays out of the spec, which would otherwise change every
  year: it's the API's alone. `ValueCodesTest` checks the codes against the rules
  the API refuses with.
- A rule that depends on what's stored, such as a name required only for a new person, is the API's
  alone, and isn't in the spec.
- A list field that refers to its value type's schema, `@field:Schema(ref = ...)` on a `List`, is
  written as the `$ref` alone: springdoc would write `type` and `items` beside it, and Orval reads
  those over the schema's, losing its items' rules. A springdoc customiser in `ValueSchemas` drops them.
- A list whose items aren't a value type, such as a wine's offers, whose items differ between the add
  and the change requests, has no schema of its own. Its field writes its `maxItems`, from the
  domain's rule, and names the value type its codes come from in `x-value-type`:
  `@field:ArraySchema(maxItems = ListingRules.OFFERS_MAX, extensions = ...)` gives
  `x-value-type: listing.offers`, `ListingRules.OFFERS`, so a 21st offer is `listing.offers.too_many`;
  `ValueCodesTest` checks that code is `ListingCodes.OFFERS_TOO_MANY`.
- Each operation names the permission its use case declares, as OpenAPI's own security scope:
  `security: [{session: ["account:details:change"]}]`, written by a springdoc customiser from the use
  case. A controller method names the command or query it sends, `@Sends(ChangeAccountDetails.Command::class)`;
  the customiser asks the dispatcher for the permission of the use case that takes it. A test fails
  on an endpoint without `@Sends`. The scheme is `session`, the `lume_session` cookie, or
  `adminKey`, the `Lume-Api-Key` header, for a path under `/admin/`. Each spec declares only the schemes
  its operations use. An operation whose permission the `AnonymousActor` holds needs no credentials,
  so an empty requirement comes before its scheme's: `security: [{}, {session: ["identity:sign-in-links:request"]}]`.
  It carries no scope, so each operation still names exactly one permission.
  Every permission is also published as one enum schema, `Permission`, which a response's
  `permissions` refers to: every permission a module declares, from `PermissionCatalogue.declared`,
  sorted, whether its use case exists yet or not, so a response never holds a permission the enum
  lacks. Each group has its own: the admin spec's lists the permissions the `AdminActor` holds, the
  public spec's every other, so an admin-only change leaves `openapi.json` as it was. The public
  spec's also lists, under `x-held-outside-accounts`, sorted, the permissions a person holds outside
  any account, `PermissionCatalogue.heldOutsideAccounts`: their own and anyone's, which an app counts
  as held whatever the account.
- `AdminCalls`, in `platform/security/`, holds the admin path (`/admin/**`) and header (`Lume-Api-Key`):
  the spec's groups and scheme, and `identity`'s admin chain and key filter, all read them there. A
  path is an admin one when the controller's mapping and the method's, joined, start with `/admin`.
- Each controller method lists the codes it can refuse with, `@Refuses(NAME_TOO_LONG, NAME_REQUIRED,
  ...)`, matching its use case's file. The codes are `const val` strings (see `error/errors.md`). A
  springdoc customiser gives every operation a `default` response in `application/problem+json`,
  whose schema is `Problem` with `code` narrowed to an enum: the method's codes, then the machinery's
  own, which every endpoint can answer with. So clients get a typed list of each call's refusals.
  springdoc's own generic error responses are off.

## The clients

`@cantilevr/lume-api-client` and `@cantilevr/lume-api-admin-client` are generated from the spec with
Orval: the types, one function per endpoint, named after its operation id, such as
`inviteOwner(body)`, and a Zod schema per request, from the spec's rules, so an app checks a field
before sending it and shows the code the API would, worked out as above. The API stays the authority.
Every generated call goes through one hand-written function, the mutator, kept in `clients/mutator/`
beside Orval's configuration and shared by both packages.

- Both live in one pnpm workspace, `clients/`: `orval.config.ts` and `scripts/extras.ts` at its root,
  a directory per package, `api-client/` and `admin-client/`, and the mutator's, `mutator/`. What's generated goes in each package's
  `src/generated/`, which isn't committed; `src/index.ts` exports it all, with the mutator's
  `configure`, `LumeApiError`, `isRefusal` and `codeOf`. `pnpm --dir clients build` generates,
  then bundles each package with tsdown into its `dist/` (`index.js` and `index.d.ts`), with the
  mutator inlined, so the mutator is never published. `pnpm --dir clients check` builds, then checks
  the format and types and runs the tests; CI runs it on every pull request.
- `@cantilevr/lume-api-client` is generated in Orval's `react-query` mode, so beside the functions it
  has the hooks, query options and query keys the apps read through (`@tanstack/react-query` is a peer
  dependency). `@cantilevr/lume-api-admin-client` has the functions only, for `lume-cli`.
- The Zod schemas are Orval's `zod` mode, exported as one namespace, `schemas`, and named by Orval
  after the operation and the part of the request: `schemas.InviteOwnerBody`, and, for an operation
  with them, `schemas.<Operation>Params` for its path and `schemas.<Operation>QueryParams` for its
  query. They stay in their namespace because Orval's own names clash with the types':
  `<Operation>Params` is the query's type in the client but the path's schema in the Zod output.
  Beside each schema, Orval writes each of its numeric rules as a constant in the same namespace, such
  as `schemas.addWineBodyGrapesMax` (10) and `schemas.changeWineBodyOffersMax` (20), named after the
  body and the field: a form reads its limits from them rather than writing the numbers itself.
- The hooks and keys keep Orval's names: `useChangeAccountDetails` is the generated mutation hook,
  `getGetAccountQueryKey` the key for operation `getAccount`.
- A call answers its response's data itself, not Orval's `{ data, status, headers }`
  (`includeHttpResponseReturnType: false`), since every answer but a 2xx throws. Failures are thrown,
  not returned as results, as TanStack Query expects.

| The mutator | Does |
|---|---|
| Setup | An app calls `configure({ baseUrl, headers, retries, attemptTimeoutMs, callTimeoutMs })` once, at startup: Console with `VITE_API_URL`, `lume-cli` with its address and its API key header. A setting left out, or given as `undefined`, keeps its default |
| Credentials | Every request is sent with `credentials: 'include'`, so the session cookie crosses to the API's origin |
| `Idempotency-Key` | Made, a UUIDv7, for every request that changes something (any method but `GET` and `HEAD`), and reused on that request's retries |
| Retries | As below; an app can change the retries and both timeouts |
| Failures | Throws `LumeApiError`, which the hooks also type their errors as (Orval's `ErrorType`): `status`, `code`, `params`, `fields` (each with its field, code and params) and `traceId`, from the problem response and `Lume-Trace-Id` |
| No answer | After the retries, a network error, a timeout, or a 502, 503 or 504 throws `LumeApiError` too, with the code `client.api.unreachable`, the status when there was one, and the original error as its `cause` |
| An answer that isn't a problem | Any other failure that isn't `application/problem+json`, or a 2xx whose body isn't JSON, throws `LumeApiError` with the code `client.api.unexpected` and its status, without retrying. A body the client doesn't read is cancelled, so it doesn't hold the connection |
| Cancelled | A call its caller cancels, through its `signal`, even while its answer is still being read, stops at once, and the cancellation is rethrown as it is, so TanStack Query sees a cancellation |

| The API answers | The client |
|---|---|
| No answer, or 502, 503, 504 | Retries, with the same key |
| 409 `command.in_progress` or `account.invite.in_progress` | Retries, with the same key |
| 429 | Doesn't retry: the app shows it, from `params.retryAfter` |
| Anything else | Doesn't retry |

- The client alone decides when to retry: it ignores `Retry-After`, which the API sends only with a
  429.
- By default, at most 4 retries, 5 attempts in all, waiting 250 ms, 1, 2 then 4 seconds, each wait a
  random time between half and all of it, so clients that failed together don't retry together.
  Each attempt times out after 5 seconds (`attemptTimeoutMs`), and the call as a whole after 10
  (`callTimeoutMs`): the API's slowest foreground work, a call to R2, is capped at 8 seconds, after
  which it answers 503 itself. A retry still runs while time is left, cut to what remains; when the
  time runs out, during an attempt or a wait, the call throws its last attempt's failure. A write
  abandoned at 5 seconds is retried with the same key, so it finds its command in progress and waits
  for it.
- A call can turn the retries off for itself, `retry: false`, when it must see a failure at once.
- `codeOf(issue, schema)` turns a Zod schema's failure into its lume code, by the table above, so an
  app shows the same sentence before sending as after. A Zod issue names the field but not its value
  type, so `codeOf` looks the field up in `fieldsOf`, by the schema: `codeOf(issue,
  schemas.InviteOwnerBody)` for `person.name` gives `identity.person.name.too_long`. A required field
  left out, or sent empty, gives `<schema>.required`; a field with no value type,
  `request.field.malformed`. A code the schema names in `x-codes` replaces the rule's: `extras.ts`
  writes them as `codesOf`, by schema, which `codeOf` reads. `codeOf` gives a `required` code only
  where the body's operation answers it, by `refusalsOf` (`InviteOwnerBody` is `inviteOwner`'s);
  where it doesn't, and answers the field's `invalid` code, it gives that. So a blank `language`
  gives `language.required` in `ChangeMeBody`, as change-my-language answers, and `language.invalid`
  in `InviteOwnerBody`, where a language left out is Portuguese and a blank one is refused; a blank
  `whatsapp` in `ChangeAccountDetailsBody` gives `account.whatsapp.invalid`, as `PhoneNumber.of`
  answers. An app parses with Zod's `reportInput: true`, since only an issue that
  carries its input tells an empty email from an invalid one, and trims text before checking it,
  since Zod's `min(1)` takes a value of spaces the API refuses as `<schema>.required`.
- A money's own rule is on its `cents`, so `codeOf` gives it on `<field>.cents`, as Zod reports it,
  while the API's domain names the money itself: an offer at 0 cents is `offers.0.price.cents` before
  sending and `offers[0].price` after. A form shows both under the price.
- `codeOf` reads fields at the top of a request, or in an object that's always sent. Zod reports a
  nullable object's fields as one failure on the object (`account`, not `account.name`), so
  `codeOf` gives only the first of them, and a form would show it on the object: a form never sends
  a nullable object.
- A translated text, `Map<String, String>` in a request, is a map in the spec: an object whose
  `additionalProperties` is the text's value type, such as `listing.name`. The field refers to its
  value type as any field does, `@field:Schema(ref = "#/components/schemas/listing.name")`. springdoc
  writes that as a plain `$ref`, without asking the converters, so `TranslatedTextSchemas`, a
  `ModelConverter` in `platform/web` beside `ChangeSchemas`, rewrites the `$ref` of every `Map` field
  of a model, a request's or a response's. It rewrites a `Change` of one too, nullable or not, and
  works whichever of the two converters runs first. A nullable map is `type: [object, null]`, and a
  `Change` that can clear one is `oneOf` the map and `null`. A field renamed for JSON
  (`@JsonProperty`) isn't rewritten, as it isn't by `ChangeSchemas`: both match Kotlin's names.
  `fieldsOf` follows a map to its values, under `*`, and `codeOf` reads an issue on one by its key,
  so `name.pt` over 120 characters gives `listing.name.too_long` on `name.pt`, whether the map is
  nullable or not. One entry covers every language, so a new language needs nothing in the client.
- Codes the client makes itself start with `client.`, so they never clash with the API's.
- `isRefusal(error, code)` tells whether an error is that refusal, with the code checked against the
  spec's codes and the client's own, so an app can treat one refusal on its own:

  ```ts
  catch (e) {
    if (isRefusal(e, 'identity.link.too_soon')) showCountdown(e.params.retryAfter)
    else throw e
  }
  ```

- Beside what Orval generates, the client has `Permission`, the type of every permission (Orval's,
  from the spec's `Permission` enum), and what `scripts/extras.ts`, run after Orval, writes from the
  spec, since Orval doesn't read the security scopes and gives each operation's codes only as a type:
  - `permissionOf`, each operation's permission by operation id, such as
    `permissionOf.changeAccountDetails`.
  - `refusalsOf`, each operation's refusal codes by operation id, from its `default` response:
    `refusalsOf.inviteOwner`.
  - `refusalCodes`, every code in the spec once, sorted, and its type `RefusalCode`.
  - `ownPermissions`, the permissions held outside any account, from the `Permission` schema's
    `x-held-outside-accounts`, typed as `readonly Permission[]`; only a client whose spec has them,
    the api client.
  - `fieldsOf`, for each request schema, the value type of each field that has one, by its path,
    `[]` standing for an array's index and `*` for any key of a map, such as a translated text's
    language: `fieldsOf.InviteOwnerBody["person.name"]` is `identity.person.name`,
    `fieldsOf.AddWineBody["name.*"]` is `listing.name`, and
    `fieldsOf.AddWineBody["offers[].price.cents"]` is `listing.offer.price.cents`. A list has its own
    entry beside its items': a `$ref` to a list schema gives both, `grapes` as `cellar.grapes` and
    `grapes[]` as `cellar.grape`, and a list field's `x-value-type` gives the list's, `offers` as
    `listing.offers`.
  - `codesOf`, for each value schema that names its own codes, its `x-codes`:
    `codesOf["account.logo.size"].too_large` is `account.logo.too_large`.
- A test reads each client's exports back against its spec file: a function per operation, a Zod
  schema per request, `Permission`, `permissionOf`, `ownPermissions`, `refusalsOf`, `refusalCodes`
  and `fieldsOf`. The mutator's tests check `codeOf` with `codesOf` and `refusalsOf`.
  The mutator's tests run it against a stubbed `fetch`, with fake timers.
- What the client doesn't do: each app has its own sentence for each code, and shows a failure its
  own way.

### Publishing

Each client is published to GitHub Packages (`npm.pkg.github.com`) when a pull request merges into
the integration branch, by `release.yml`, at lume-api's version for that merge (doc-6, Versions). A
release run by hand on an integration branch after it rebases (see `patterns/testing.md`, "The
contract") picks and publishes them the same way.
Each client is compared with its own latest version on GitHub Packages, not with lume-api's latest
release, so a publish that failed is caught up by the next merge. A merge publishes a client when:

| When | Why |
|---|---|
| GitHub Packages has no version of it yet | Its first version, whatever the bump: lume-api's version at that merge, not 0.1.0 |
| Its spec file changed since its latest version's release, as oasdiff sees it | `openapi.json` for `@cantilevr/lume-api-client`, `openapi-admin.json` for `@cantilevr/lume-api-admin-client`, compared with the file of the same name on that release. An admin-only change leaves the api client as it was |
| Its spec's permissions held outside any account changed since its latest version's release | oasdiff doesn't read `x-held-outside-accounts`, so a permission moving between a role and a person's own, with the `Permission` enum unchanged, is compared on its own: `ownPermissions` would otherwise stay as it was |
| Its code changed since its latest version's tag | Its own `package.json` or `src/`, or what both are built from: the mutator, `scripts/extras.ts`, the Orval or tsdown config, `clients/package.json`, `tsconfig.json`, `pnpm-workspace.yaml` or the lockfile. A change only to the tests doesn't count. So a mutator fix ships at the patch version, with no change to the spec |

Otherwise the merge doesn't publish it, so a client's versions skip the API's versions that didn't
change it. A client already published at the merge's version is skipped, so a re-run of a publish
that failed halfway publishes only what's missing.

- `scripts/clients.sh` picks the clients, and `.github/actions/clients` runs it. It reads each
  client's versions from GitHub Packages with `PACKAGES_READ_TOKEN`, a classic token with
  `read:packages`, since GitHub promises that endpoint only to one; the workflow's own token reads
  the releases and publishes. A 404 means none yet, and any other failure fails the job rather than
  publishing. A latest version without its tag, or a release without its spec file,
  fails the job too.
- `release.yml` publishes each chosen client even when another fails, then fails if any did.
- `version.yml`'s comment on the pull request names the clients merging would publish.
- Each package publishes `dist/` only. Its dependency is `uuid`, which the mutator uses; `zod`, and
  for the api client `@tanstack/react-query`, are peers. The mutator is a dev dependency, bundled in.
- An app installs a new client version in its own pull request (doc-7). Reading from GitHub Packages
  needs a token with `read:packages`.
