# shared

What every module uses and no module owns: ids and values, actors, the use case machinery, events,
errors, files, jobs and the clock. It depends on no module; where it needs a module's answer, it
declares an interface that module implements. Drawn as Foundation builds it.

## Ids and values

```mermaid
classDiagram
  class AccountId {
    <<value class>>
    +UUID value
    +new()$ AccountId
  }
  class PersonId {
    <<value class>>
    +UUID value
    +new()$ PersonId
  }
  class CommandId {
    <<value class>>
    +UUID value
  }
  class Email {
    <<value class>>
    +String value
    +of(raw)$ Email
  }
  class Language {
    <<enum>>
    PT
    EN
  }
  class Module {
    <<enum>>
    ACCOUNT
    IDENTITY
    NOTIFICATION
    CELLAR
    MENU
    and the other products
    +String key
    +Boolean isProduct
  }
  class FileKey {
    <<value class>>
    +String value
  }
```

- Ids are value classes over a UUID; `new()` makes a UUIDv7.
- `Email` is trimmed and lowercased, at most 254 characters, with a light format check.
- `Module.key` is the lowercase name, such as `restaurant-apps`. `isProduct` marks the products; the
  others (`account`, `identity`, `notification`) always run.

## Actors and the current call

```mermaid
classDiagram
  class Actor {
    <<sealed interface>>
    +Set~Permission~ own
  }
  class AnonymousActor {
    <<object>>
  }
  class PersonActor {
    +PersonId person
  }
  class AdminActor {
    <<object>>
  }
  class SystemActor {
    <<object>>
  }
  Actor <|.. AnonymousActor
  Actor <|.. PersonActor
  Actor <|.. AdminActor
  Actor <|.. SystemActor
  class CurrentCall {
    +Actor actor
    +CommandId? commandId
    +Instant occurredAt
    +String? requestHash
  }
  CurrentCall --> Actor
```

- `own` is each kind's own permissions, listed in code. A person's roles add the rest, per account.
- `CurrentCall` is filled by Spring Security's filter for a request, by `Listening` for a listener and
  by `Jobs` for a job, and read wherever it's needed.

## Use cases and the dispatcher

```mermaid
classDiagram
  class Command~R~ {
    <<interface>>
  }
  class Query~R~ {
    <<interface>>
  }
  class ForAccount {
    <<interface>>
    +AccountId account
  }
  class UseCase~I, R~ {
    <<interface>>
    +Permission permission
    +execute(input I) R
  }
  class CommandUseCase~C, R~ {
    <<interface>>
  }
  class QueryUseCase~Q, R~ {
    <<interface>>
  }
  UseCase <|-- CommandUseCase
  UseCase <|-- QueryUseCase
  class Permission {
    <<data class>>
    +Module module
    +String resource
    +String verb
    +String key
  }
  class Dispatcher {
    +send(command Command~R~) R
    +ask(query Query~R~) R
  }
  class PermissionGate {
    <<interface>>
    +allows(actor, account, permission) Boolean
  }
  class ProductGate {
    <<interface>>
    +hasProduct(account, product) Boolean
  }
  Dispatcher ..> CommandUseCase : finds by the command's type
  Dispatcher ..> QueryUseCase : finds by the query's type
  Dispatcher ..> PermissionGate : implemented by identity
  Dispatcher ..> ProductGate : implemented by account
  Dispatcher ..> ForAccount : reads the account
  Dispatcher ..> CommandLog : claims
```

- A command or query object implements `Command<R>` or `Query<R>`, naming its result's type, and
  `ForAccount` when it's about an account.
- A use case implements exactly one of `CommandUseCase` or `QueryUseCase`, so a query can never be
  sent with `send`.
- At startup the dispatcher maps each command and query type to its use case, and refuses to start
  if a type has none, or two.

## The command log and transactions

```mermaid
classDiagram
  class CommandLog {
    <<interface>>
    +claim(id, name, actor, account, occurredAt, hash) Claim
    +logUnclaimed(id, name, actor, account, occurredAt)
    +markWritten(id)
    +finish(id, result)
    +release(id)
  }
  class Claim {
    <<sealed>>
    New
    Running
    Written
    Done(result)
  }
  class JooqCommandLog
  JooqCommandLog ..|> CommandLog
  class InAccount {
    <<annotation>>
  }
  class InAccountAspect
  class LumeTransactionManager {
    +prepareTransactionalConnection(connection, definition)
  }
  InAccountAspect ..> InAccount : reads the annotated argument
  InAccountAspect ..> LumeTransactionManager : hands it the account
  LumeTransactionManager ..> CurrentCall
  LumeTransactionManager ..> CommandLog
```

- A `@Transactional` service method takes its account as a parameter marked `@InAccount`.
  `InAccountAspect` runs just before the transaction opens and hands that account to the transaction
  manager. A test fails on a `@Transactional` method without exactly one `@InAccount` parameter,
  unless it's marked as outside any account.
- As each transaction opens, `LumeTransactionManager` sets `app.account_id` and `app.command_id`, and
  marks the claim written or logs an unclaimed command under that account.

## Events

```mermaid
classDiagram
  class EventHeader {
    +Actor actor
    +Instant occurredAt
    +AccountId? accountId
    +CommandId? commandId
  }
  class Event {
    <<interface>>
    +EventHeader header
  }
  class AccountEvent {
    <<interface>>
  }
  Event <|-- AccountEvent
  class EventPublisher {
    <<interface>>
    +header() EventHeader
    +publish(event)
  }
  class ModulithEventPublisher
  ModulithEventPublisher ..|> EventPublisher
  class Listening {
    +handle(event, listener, block)
  }
  class EventRetryJob
  EventPublisher ..> CurrentCall : builds the header from it
  Listening ..> CurrentCall : fills it from the header
```

- An `AccountEvent` checks when it's made that its header has an account and a command.
- `Listening` sets `CurrentCall` from the event's header, with the listener's command id: a UUIDv5
  derived from the publishing command's id and the listener's name. A redelivery to the same listener
  is then a retry, and each listener gets its own id.
- `EventRetryJob` hands out undelivered events that are due, 1, 2, 4... minutes apart, capped hourly,
  reporting after 10 failures.

## Errors

```mermaid
classDiagram
  class Refusal {
    <<sealed exception>>
    +ErrorCode code
    +Map params
  }
  class Refused
  class Invalid {
    +List~FieldError~ errors
  }
  class NotFound
  class NotAllowed
  class Conflict
  class TryLater {
    +Duration retryAfter
  }
  Refusal <|-- Refused
  Refusal <|-- Invalid
  Refusal <|-- NotFound
  Refusal <|-- NotAllowed
  Refusal <|-- Conflict
  Refusal <|-- TryLater
  class FieldError {
    +String field
    +ErrorCode code
    +Map params
  }
  class ErrorCode {
    +Module module
    +String thing
    +String problem
    +String key
  }
  class Fields {
    +field(name, build) T
    +orThrow()
  }
  class ProblemHandler {
    +toProblem(refusal) ProblemDetail
  }
  Invalid --> FieldError
  Fields ..> Invalid
  ProblemHandler ..> Refusal
```

| Refusal | Status |
|---|---|
| `Refused` | 422, with its code |
| `Invalid` | 422, `request.invalid`, with an entry per field |
| `NotFound` | 404 |
| `NotAllowed` | 403 |
| `Conflict` | 409 |
| `TryLater` | 429 or 503, with `Retry-After` |

- Refusals are exceptions, so a refused command's transaction rolls back by itself.
- `ErrorCode` is built from its module, like a permission, and reads `account.name.too_long`. Each
  module declares its codes in one place. Each use case's possible codes are listed in its module's
  doc.
- `Fields` builds every value type from a request and collects every refusal; `orThrow` throws
  `Invalid` with all of them.
- `ProblemHandler` turns a `Refusal` into a problem details response; anything else is a 500, logged,
  with no detail sent.

## Files

```mermaid
classDiagram
  class FileStore {
    <<interface>>
    +signUpload(key, contentType, ttl) URL
    +describe(key) StoredFile?
    +copy(from, to)
    +delete(key)
    +publicUrl(key) URL
    +signDownload(key, ttl) URL
  }
  class SpacesFileStore
  SpacesFileStore ..|> FileStore
  class StoredFile {
    +FileKey key
    +Long size
    +ByteArray firstBytes
  }
  class FileType {
    <<enum>>
    PNG
    JPEG
    WEBP
    PDF
    +detect(firstBytes)$ FileType?
  }
  class FileRules {
    +Set~FileType~ types
    +Long maxSize
    +check(file) FileType
  }
  class Upload {
    +URL url
    +FileKey key
    +Instant expiresAt
  }
  class FileKeys {
    +pending()$ FileKey
    +final(account, module, type)$ FileKey
  }
  FileRules ..> FileType
  FileRules ..> StoredFile
```

- `FileType` recognises a file by its first bytes, never by its name or declared type.
- Each module declares the `FileRules` of its kinds of file.
- Keys are `pending/<uuid>` until accepted, then `accounts/<accountId>/<module>/<uuid>.<ext>`, so an
  account's files are one prefix.

## Jobs and the clock

```mermaid
classDiagram
  class Jobs {
    +run(name, block)
  }
  class AccountDirectory {
    <<interface>>
    +openAccounts() List~AccountId~
  }
  class ClockConfig {
    +clock() Clock
  }
  Jobs ..> CurrentCall : sets SystemActor and now
  Jobs ..> AccountDirectory : implemented by account
```

- A job is a method in a module's `adapter/job/`, with `@Scheduled` and ShedLock's
  `@SchedulerLock`. Its body runs inside `jobs.run(name) { ... }` and sends commands through the
  dispatcher.
- `ClockConfig` is the one place the real clock is made; tests replace it.

| Job | Lives in | Runs | Does |
|---|---|---|---|
| Delete dead links | `identity` | Daily | Links used, cancelled or expired over a day ago |
| Delete ended sessions | `identity` | Daily | Sessions ended over 30 days ago |
| Clear results | `shared` | Hourly | Command results over 24 hours old, account by account |
| Retry events | `shared` | Every minute | Undelivered events that are due |
| Delete delivered events | `shared` | Daily | Events delivered over 90 days ago |
