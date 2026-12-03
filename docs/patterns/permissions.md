# Permissions

What a person may do, and how the API checks it.

## Permissions and roles

- A permission is what one use case needs: a value of `Permission`, written in code, named
  `<module>:<resource>:<verb>` in lowercase, such as `cellar:wines:add`. The apps see permissions by
  these names. Verbs of more than one word take a hyphen: `turn-on`.
- A permission is built from its module: `Permission(Module.CELLAR, "wines", "add")`. Each module
  declares its permissions in one place, such as `CellarPermissions.WINES_ADD`, and use cases refer to
  them by name, never by string.
- That object implements `DeclaredPermissions` and is a bean, so the gate knows it: its `roles` are the
  permissions a role may grant, and `anonymous`, `person`, `admin` and `system` those each actor holds
  of its own. The API refuses to start when a permission is in `roles` and in `person`, `admin` or
  `system` (see `modules/platform/security/actors.md`).
- A permission belongs either to the account, such as editing the menu or the account's details, or
  to a venue, such as running the room.
- A role is a fixed set of permissions, written in code. Customers can't change roles or make their
  own.
- `OWNER` is the role with every role permission, including those added later. What only owners may do is a
  permission no other role has. An account has one or more owners, never fewer than one. The other
  roles come with the release that adds team members.

## Who holds what

```mermaid
erDiagram
  PERSON ||--o{ MEMBERSHIP : holds
  ACCOUNT ||--o{ MEMBERSHIP : has
  MEMBERSHIP ||--o{ VENUE_ROLE : "a role in a venue"
  VENUE ||--o{ VENUE_ROLE : in
  MEMBERSHIP {
    uuid person_id
    uuid account_id
    text account_role "the role for the whole account, or none"
  }
  VENUE_ROLE {
    uuid venue_id
    text role
  }
```

Roles are values written in code, not rows. The tables themselves are drawn with `identity`.

- A membership holds a role for the whole account, a role for each of some venues, or both.
- An account permission is granted by the role for the whole account.
- A venue permission is granted by the role in that venue, the one named in the path, or by the role
  for the whole account, which counts in every venue.

## The check

- Every use case implements `UseCase` and declares its `permission`. The compiler refuses one that
  doesn't.
- The machinery every use case runs in checks the actor's roles before the use case starts, and
  refuses with a 403, or a 401 `auth.required` when the actor is the anonymous one, who sent no
  credentials.
- Every use case has a named permission, queries included. What a caller with no credentials may do
  is the Anonymous actor's permissions, the open permissions, listed in code by each module. A
  signed-in person holds them too.
- A rule about whose thing it is, such as staff seeing only their own shifts, lives inside the use
  case, as a rule of the domain.
- Admin use cases have their own named permissions, like any other. The Admin actor holds exactly
  those, listed in code, and no role ever holds them.
- A few permissions apply outside any account, such as listing the accounts one belongs to. The
  Person actor holds them, listed in code, beside what their roles grant.
