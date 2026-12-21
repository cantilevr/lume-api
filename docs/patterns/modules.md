# Modules

What a module is, how modules use each other, and how one is laid out inside.

The API is one Spring Modulith application, made of modules:

- One module per product (`cellar`, `menu`, `team` and the rest), named after its document in
  `lume-backlog`.
- Four base modules the products need: `identity` (who signs in), `account` (the customer and its
  products), `notification` (the messages sent to people) and `listing` (what an account sells,
  beneath both Cellar and Menu).
- `Module`, an enum in `shared`, lists every module by its lowercase name (`account`, `cellar`,
  `restaurant-apps`) and marks which are products. Products are those modules, not a second list. It
  lists every product in `lume-backlog`'s Product lines from the start, so an account can have a
  product on before its module is built. A test fails if a module has no entry, or a base module's
  entry has no module; a product's entry may have none yet.
- `shared`: the values the modules share to talk about the business: the ids (`AccountId`,
  `PersonId`, `VenueId`, `MagicLinkId`, `ListingId`, `OfferId`, `TextId`), `Email`, `Language`, `Module`, `Money`, and the codes they refuse with.
  It depends on nothing.
- `platform`: the machinery every use case runs in, one sub-package per concern: `command`,
  `security`, `event`, `error`, `web`, `mcp`, `limits`, `persistence`, `files`, `jobs`, `live`,
  `observability`, and `testing` in the test sources. It holds no product's rules, and depends only on `shared`.
- Modules depend on `shared` and `platform`; `platform` on `shared`; `shared` on nothing. Where
  `platform` needs a module's answer, it declares an interface that module implements. Its tests
  hold to it too: Konsist checks that nothing in `platform`, main or test, imports a module's code.
- `platform` is an open module for Spring Modulith (`@ApplicationModule(type = OPEN)`, on
  `PlatformModule`), since every module uses its sub-packages. Its jOOQ classes stay its own, as
  Konsist checks.

## Between modules

- A module shows the others two things: its `Api` interface, whose functions return types made for
  their callers, and its events. The front door is the module's own package; `events/` is a named
  interface, `@NamedInterface("events")` on a `@PackageInfo` class in it. Everything else is hidden, and Spring Modulith's test fails if
  anything reaches past them.
- Modules depend on each other one way, with no cycles.
- A module links to another's data by id only.
- A front door's types are its own, never the domain's. A value type other modules need, such as
  `identity`'s `PersonName`, is copied into the front door with the same rules, and the `Api`'s
  implementation maps it to the domain's. A test checks that both copies refuse the same values.
- A service calls another module's `Api`. A call that changes something joins the service's
  transaction (see `events.md`).
- A module's `Api` is implemented by a class in its `application/`, which calls that module's
  services, never its use cases. It never calls outside services, since it runs inside the caller's
  transaction.
- Each module's tables are in its own Postgres schema, named after it. Foreign keys stay inside a
  schema. jOOQ generates each schema's classes into its own module's `jooq/`, committed with the
  migrations that make them (see `modules/platform/persistence/persistence.md`), and Konsist checks
  that no module uses another's, or `platform`'s.

## Inside a module

```
<module>/
  <Module>Api.kt           the functions other modules may call
  events/                  the events it publishes
  internal/
    core/
      domain/              entities, value types, and domain services when a rule spans entities
        error/             the module's error codes, <Module>Errors
      application/
        api/               <Module>ApiImpl, the Api's implementation, calling services
        permission/        the module's permissions, <Module>Permissions
        view/              the views several use cases answer with
        command/           use cases that change something
        query/             use cases that only read
        service/           what the use cases call: transactional stores, and wrappers of outside services
        port/              the interfaces the services need: repositories and outside services
    adapter/
      web/                 controllers
      mcp/                 the module's tools for agents, one <UseCase>Tool each (see agents.md)
      event/               listeners for other modules' events
      job/                 jobs that run on a schedule
      persistence/         jOOQ, implementing the repositories
        jooq/              the classes jOOQ generates from the module's schema, committed
        migration/         its Flyway migrations, as resources (afterMigrate.sql is platform's)
      <service>/           one per outside service, such as resend/
```

```mermaid
flowchart LR
  subgraph in["Adapters in"]
    web["web: controllers"]
    mcp["mcp: tools"]
    event["event: listeners"]
    job["job: jobs"]
  end
  dispatcher["Dispatcher, in platform"]
  subgraph core["Core"]
    usecase["Use cases: command, query"]
    service["Services"]
    domain["Domain"]
    port["Ports"]
  end
  subgraph out["Adapters out"]
    persistence["persistence: jOOQ"]
    outside["outside services: Resend, R2"]
  end
  other["Another module's Api"]
  callers["Other modules"] --> apiimpl["Api implementation"]
  apiimpl --> service
  web --> dispatcher
  mcp --> dispatcher
  event --> dispatcher
  job --> dispatcher
  dispatcher --> usecase
  usecase --> service
  service --> domain
  service --> port
  service --> other
  persistence -. implements .-> port
  outside -. implements .-> port
```

- **The domain** is pure Kotlin. Entities and value types check their own rules and change their own
  state. A domain service is a rule over several entities that belongs to none of them, such as
  placing a booking on a table. It takes them as arguments and calls nothing.
- **A use case** is one class with one function, taking its own command or query object. It calls
  services only, in order, and is reached only through the `Dispatcher` (see `commands.md`).
- **Commands only load and save; queries and jobs may query.** On the write path, a repository finds
  things by what they are, never by a rule: by id or a unique key, or everything one owner has, such as
  a person's links. The one named exception is `cellar`'s `SameWineRepository.findSame(account,
  producer, vintage, except)`, a lookup by criteria on the write path: the duplicate rule (a wine
  whose producer, name and vintage match another's is refused) can't be decided from what one wine's
  load brings, and no unique key can hold it, since a name is translated and compared in every
  language. It reads under `cellar`'s `WINE_IDENTITY` lock, and the domain still decides among what it
  finds. A Konsist rule names it. It inserts, updates with the version check, and deletes one. The domain decides
  among what was loaded. Queries and jobs may also query by any criteria, page, count and join, and jobs
  may delete or update in bulk. A job's bulk write that repeats a domain rule, such as which links are
  dead, has a test checking it agrees with the domain.
- **Mapping** lives outside the domain: a class converts from and to a domain object itself, such as
  `AccountView.from(account, logoUrl)`, and the domain knows nothing of it.
- **A service** is a concrete class. A `@Transactional` one loads through ports, lets the domain
  decide, saves and publishes events; another wraps an outside service.
- **Adapters** connect the core to the outside. Controllers, tools, listeners and jobs send commands and queries
  through the `Dispatcher`. Persistence and outside services implement the ports.
- Konsist checks the direction:
  - the domain imports nothing from `application/` or `adapter/`;
  - the core imports neither Spring web nor jOOQ;
  - only adapters import the adapter libraries.
