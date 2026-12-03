# Change my language

## What it does

The signed-in person sets their language, Portuguese or English. The emails the API sends them
follow it from then on. It carries no version: it states a fact, so it locks the person's row, and
of two changes at once the last one wins.

## Who

`identity:me:change-language`, held by every `PersonActor`.

## The endpoint

`PATCH /identity/me`, with `language`. It answers 200, as getting me.

## The command

Outside any account: neither claimed nor logged. It takes the person from the actor.

```mermaid
classDiagram
  class ChangeMyLanguage {
    <<CommandUseCase>>
    +permission ME_CHANGE_LANGUAGE
    +execute(Command) MeView
  }
  class ChangeMyLanguage_Command {
    +PersonId person
    +Change~Language~ language
  }
  ChangeMyLanguage ..> ChangeMyLanguage_Command
  ChangeMyLanguage ..> MeView : MeView.from(person)
  ChangeMyLanguage --> PersonStore
```

## Refusals

| Status | Code | When |
|---|---|---|
| 422 | `request.invalid`, field `language`: `language.invalid` | Neither `pt` nor `en` |
| 422 | `request.invalid`, field `language`: `language.required` | `null`, or empty |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Client
  participant Ctl as IdentityController
  participant D as Dispatcher
  participant UC as ChangeMyLanguage
  participant St as PersonStore
  participant Repo as PersonRepository
  C->>Ctl: PATCH /identity/me, with language
  Ctl->>D: send(ChangeMyLanguage.Command), with the actor's person
  D->>D: allows PersonActor identity:me:change-language
  D->>UC: execute(command), not claimed
  UC->>St: changeLanguage(person, language)
  St->>Repo: lock(person)
  St->>St: person.changeLanguage(language.or(current))
  opt it changed
    St->>Repo: update(person)
  end
  UC->>UC: MeView.from(person)
  UC-->>D: the view
  D-->>Ctl: the view
  Ctl-->>C: 200
```
