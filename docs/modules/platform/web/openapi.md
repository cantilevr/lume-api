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
| A `Change` field | Optional and nullable: left out, or sent as `null` |
| A page | `{items, next, total}`, one schema per item type, such as `AccountResponsePage` |
| A response field that may be empty | Required and nullable: always present, possibly `null` |
| Admin endpoints | Their own group and file, generated into the admin client only |

- Each value type has its own schema in the spec, named after its codes' prefix, with its rules; a
  request field built from it refers to it. Each value type's `ValueSchema` is a Spring bean, `shared`'s
  declared by `platform` and each module's by that module, and a springdoc customiser writes every
  one into the spec, so a rule is written once, in the domain. springdoc keeps these schemas even
  before an endpoint refers to them:

  | Value type | Schema | Rules |
  |---|---|---|
  | `AccountName` | `account.name` | `minLength: 1`, `maxLength: 80` |
  | `PersonName` | `identity.person.name` | `minLength: 1`, `maxLength: 80` |
  | `Email` | `email` | `format: email`, `maxLength: 254` |
  | `Language` | `language` | `enum: [pt, en]` |
  | `PhoneNumber`, as an account's WhatsApp contact | `account.whatsapp` | `pattern`: international form, as `PhoneNumber` defines it, spaces allowed |

- A value type's codes follow from its schema's name and the rule broken, so a client knows the code
  without asking; a test checks every value type's codes against this table:

  | Rule broken | Code |
  |---|---|
  | `required`, or `minLength: 1` once trimmed | `<schema>.required` |
  | `maxLength` | `<schema>.too_long` |
  | `minLength` above 1 | `<schema>.too_short` |
  | `format`, `pattern` or `enum` | `<schema>.invalid` |

- A rule that depends on what's stored, such as a name required only for a new person, is the API's
  alone, and isn't in the spec.
- Each operation names the permission its use case declares, as OpenAPI's own security scope:
  `security: [{session: ["account:details:change"]}]`, written by a springdoc customiser from the use
  case. A controller method names the command or query it sends, `@Sends(ChangeAccountDetails.Command::class)`;
  the customiser asks the dispatcher for the permission of the use case that takes it. A test fails
  on an endpoint without `@Sends`. The scheme is `session`, the `lume_session` cookie, or
  `adminKey`, the `X-Api-Key` header, for a path under `/admin/`. Each spec declares only the schemes
  its operations use.
  Every permission is also published as one enum schema, `Permission`, which a response's
  `permissions` refers to: every use case's permission, sorted, empty until the first use case. Each
  group has its own: the admin spec's lists the permissions the `AdminActor` holds, the public spec's
  every other, so an admin-only change leaves `openapi.json` as it was.
- `AdminCalls`, in `platform/security/`, holds the admin path (`/admin/**`) and header (`X-Api-Key`):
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
Every generated call goes through one hand-written function, the mutator, kept in `lume-api` beside
Orval's configuration and shared by both packages.

- Both live in one pnpm workspace, `clients/`: `orval.config.ts` and `scripts/extras.ts` at its root,
  a directory per package, `api-client/` and `admin-client/`. What's generated goes in each package's
  `src/generated/`, which isn't committed; `src/index.ts` exports it all. `pnpm --dir clients check`
  generates, then checks the format and types and runs the tests; CI runs it on every pull request.
- `@cantilevr/lume-api-client` is generated in Orval's `react-query` mode, so beside the functions it
  has the hooks, query options and query keys the apps read through (`@tanstack/react-query` is a peer
  dependency). `@cantilevr/lume-api-admin-client` has the functions only, for `lume-cli`.
- The Zod schemas are Orval's `zod` mode, exported as one namespace, `schemas`, and named by Orval
  after the operation and the part of the request: `schemas.InviteOwnerBody`, and, for an operation
  with them, `schemas.<Operation>Params` for its path and `schemas.<Operation>QueryParams` for its
  query. They stay in their namespace because Orval's own names clash with the types':
  `<Operation>Params` is the query's type in the client but the path's schema in the Zod output.
- The hooks and keys keep Orval's names: `useChangeAccountDetails` is the generated mutation hook,
  `getGetAccountQueryKey` the key for operation `getAccount`.

| The mutator | Does |
|---|---|
| Credentials | Every request is sent with `credentials: 'include'`, so the session cookie crosses to the API's origin |
| `Idempotency-Key` | Made, a UUIDv7, for every request that changes something, and reused on that request's retries |
| Retries | As below, with the contract's defaults; an app can change the attempts and the timeout |
| Failures | Throws `LumeApiError`: `status`, `code`, `params`, `fields` (each with its field, code and params) and `traceId`, from the problem response and `Lume-Trace-Id` |
| No answer | After the retries, a network error or a timeout throws `LumeApiError` too, with `status` and `traceId` null, the code `client.api.unreachable`, and the original error as its `cause` |

| The API answers | The client |
|---|---|
| No answer, or 503 | Retries, with the same key |
| 429, or 409 `command.in_progress` | Waits for `Retry-After`, then retries |
| 409 `account.invite.in_progress` | Retries |
| Anything else | Doesn't retry |

- A call can turn the retries off for itself, `retry: false`, when it must see the answer itself, such
  as a 429 it shows as a countdown.
- By default, at most 3 retries, 4 attempts in all, waiting 1, 2 then 4 seconds unless `Retry-After` says otherwise; each
  request times out after 30 seconds.
- `codeOf(issue)` turns a Zod schema's failure into its lume code, by the table above, so an app shows
  the same sentence before sending as after. A required field sent empty gives `<schema>.required`.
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
- A test reads each client's exports back against its spec file: a function per operation, a Zod
  schema per request, `Permission`, `permissionOf`, `refusalsOf` and `refusalCodes`.
- What the client doesn't do: each app has its own sentence for each code, and shows a failure its
  own way.
