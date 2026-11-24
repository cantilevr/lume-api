# Patterns

The patterns every module follows. A module's own classes and flows are in its doc under `modules/`.

## Modules

The API is one Spring Modulith application, made of modules:

- One module per product (`cellar`, `menu`, `team` and the rest), named after its document in
  `lume-backlog`.
- Three platform modules every product needs: `identity` (who signs in), `account` (the customer and
  its products) and `notification` (the messages sent to people).
- `shared`: what every module needs and no module owns: the ids (`AccountId`, `PersonId`,
  `VenueId`), `Money`, `Language`, the API's error type, and the machinery every use case runs in. It
  holds no product's rules and depends on no module.

### Between modules

- A module shows the others two things: its `Api` interface, whose functions return types made for
  their callers, and its events. Everything else is hidden, and Spring Modulith's test fails if
  anything reaches past them.
- Modules depend on each other one way, with no cycles.
- A module links to another's data by id only.
- A use case calls another module's `Api` directly.
- Each module's tables are in its own Postgres schema, named after it. Foreign keys stay inside a
  schema. jOOQ generates each schema's classes into its own module, and Konsist checks that no module
  uses another's.

### Inside a module

```
<module>/
  <Module>Api.kt           the functions other modules may call
  events/                  the events it publishes
  internal/
    core/
      domain/              entities, value types, and domain services when a rule spans entities
      application/
        command/           use cases that change something
        query/             use cases that only read
        port/              the interfaces the use cases need: repositories, outside services, events
    adapter/
      web/                 controllers
      event/               listeners for other modules' events
      persistence/         jOOQ, implementing the repositories
      <service>/           one per outside service, such as resend/
```

- **The domain** is pure Kotlin. Entities and value types check their own rules and change their own
  state. A domain service is a rule over several entities that belongs to none of them, such as
  placing a booking on a table. It takes them as arguments and calls nothing.
- **A use case** is one class with one function, taking its own command or query object. It loads
  through ports, lets the domain decide, saves through ports, and publishes its events through the
  `EventPublisher` port.
- **Adapters** connect the core to the outside. Controllers and listeners call use cases. Persistence
  and outside services implement the ports.
- Konsist checks the direction:
  - the domain imports nothing from `application/` or `adapter/`;
  - the core imports neither Spring web nor jOOQ;
  - only adapters import the adapter libraries.
