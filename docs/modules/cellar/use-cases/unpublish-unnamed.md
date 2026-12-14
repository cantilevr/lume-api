# Unpublish the unnamed wines

## What it does

When an owner removes a language from the account, the published wines whose name was only in that
language would show on the shared link with no name. This takes them back to drafts, keeping
everything, so the seller names them in a language the account has and publishes them again. Console
shows each with `name` among what's `missing`.

## Who

`cellar:wines:unpublish-unnamed`, held only by the `SystemActor`. Sent by the listener
`cellar:unpublish-unnamed`, on `account`'s `LanguagesChanged`, when it names a language removed.

## The command

`UnpublishUnnamed.Command : Command<Int>, ForAccount`, with the account and the languages removed,
answering how many wines it unpublished. Claimed under the account, its id made from the event and
the listener, so an event delivered twice runs it once. It calls `WineStore.unpublishUnnamed`, one
writing transaction.

```mermaid
classDiagram
  class UnpublishUnnamedListener {
    <<Component, adapter/event>>
    +NAME = "cellar:unpublish-unnamed"
    +on(LanguagesChanged)  sends only when removed isn't empty
  }
  class UnpublishUnnamed {
    <<CommandUseCase>>
    +permission WINES_UNPUBLISH_UNNAMED
    +execute(Command) Int
  }
  class UnpublishUnnamed_Command {
    <<ForAccount>>
    +AccountId account
    +List~Language~ removed
  }
  UnpublishUnnamedListener ..> LanguagesChanged : account's events named interface
  UnpublishUnnamedListener --> Dispatcher
  UnpublishUnnamedListener ..> UnpublishUnnamed_Command
  UnpublishUnnamed ..> UnpublishUnnamed_Command
  UnpublishUnnamed --> WineStore : unpublishUnnamed
```

## Refusals

None of its own. An account with Cellar off skips it quietly, as every listener's command for a
product that's off.

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant L as Listener cellar-unpublish-unnamed
  participant D as Dispatcher
  participant UC as UnpublishUnnamed
  participant St as WineStore
  participant LA as ListingApi
  participant Repo as WineRepository
  participant P as EventPublisher
  L->>D: send(UnpublishUnnamed.Command), as the SystemActor
  D->>D: cellar:wines:unpublish-unnamed, Cellar on (else skipped quietly), claim under the account
  D->>UC: execute(command)
  UC->>St: unpublishUnnamed(account, removed)
  St->>LA: nameOnlyIn(account, removed), in the same transaction
  loop each of those wines
    St->>Repo: lock(account, wine), then wine.unpublish()
    opt it was published
      St->>Repo: update(wine), raising the version
      St->>P: publish(WineUnpublished)
    end
  end
  St-->>UC: how many
```

- A language added, or the main one swapped, removes nothing, so the listener sends nothing.
- A wine unpublished this way keeps its name in the removed language, hidden: adding the language back
  shows it again, but doesn't publish the wine.
- If Cellar was off when the language went, the command was skipped, and such a wine is still
  published when Cellar is on again. The public views then show its name in the language it has, one
  of the two cases a hidden text shows, rather than a wine with no name.
- A publish or a change racing the removal can leave one too, accepted: it reads the account's
  languages before the removal commits, so it still finds the name in the language going, and it
  commits after `nameOnlyIn` has read, so this command doesn't see the wine. Such a wine stays
  published, its name showing as in the case above, until the seller changes or unpublishes it.
- The other way round is accepted too: `nameOnlyIn` reads the names before any wine is locked, so a
  change that names a wine in a language the account keeps, committing while this command waits on
  that wine's lock, is unpublished anyway. The seller publishes it again.
