# Get me

## What it does

The signed-in person reads who they are: their name, email and language.

## Who

`identity:me:view`, held by every `PersonActor`.

## The endpoint

`GET /identity/me`. It answers 200 with `id`, `name`, `email` and `language`.

## The query

It takes the person from the actor.

```mermaid
classDiagram
  class GetMe {
    <<QueryUseCase>>
    +permission ME_VIEW
    +execute(Query) MeView
  }
  class GetMe_Query {
    +PersonId person
  }
  GetMe ..> GetMe_Query
  GetMe ..> MeView : MeView.from(person)
  GetMe --> PersonReader
```

## Refusals

None of its own.

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Client
  participant Ctl as IdentityController
  participant D as Dispatcher
  participant UC as GetMe
  participant Rd as PersonReader
  C->>Ctl: GET /identity/me, with the cookie
  Ctl->>D: ask(GetMe.Query), with the actor's person
  D->>D: allows PersonActor identity:me:view
  D->>UC: execute(query)
  UC->>Rd: get(person), outside any account
  UC->>UC: MeView.from(person)
  UC-->>D: the view
  D-->>Ctl: the view
  Ctl-->>C: 200
```
