# Turn a product on

## What it does

lume turns a product on for an account. Turning on a product that's already on changes nothing, and
still succeeds. Turning a product on brings back any data it had when it was last turned off (see `tenancy.md`).

## Who

`account:products:turn-on`, held only by the `AdminActor`.

## The endpoint

`PUT /admin/accounts/{accountId}/products/{product}`, with no body. It answers 204.

## The command

`TurnProductOn.Command : Command<Unit>, ForAccount`, so it's claimed like any command. It carries no
`version`: it states a fact, which doesn't depend on what anyone saw.

```mermaid
classDiagram
  class TurnProductOn {
    <<CommandUseCase>>
    +permission PRODUCTS_TURN_ON
    +execute(Command) Unit
  }
  class TurnProductOn_Command {
    +AccountId account
    +Module product
  }
  TurnProductOn ..> TurnProductOn_Command
  TurnProductOn --> AccountStore
```

## Refusals

| Status | Code | When |
|---|---|---|
| 404 | `account.account.not_found` | No account with that id |
| 422 | `account.product.required` | The path's product is blank |
| 422 | `account.product.invalid` | The path's product isn't a product's key |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Admin client
  participant Ctl as AdminAccountController
  participant D as Dispatcher
  participant G as PermissionGate
  participant UC as TurnProductOn
  participant St as AccountStore
  participant TM as LumeTransactionManager
  participant Repo as AccountRepository
  participant DB as Postgres
  C->>Ctl: PUT /admin/accounts/[accountId]/products/[product]
  Ctl->>Ctl: map the product to a Module, or refuse
  Ctl->>D: send(TurnProductOn.Command)
  D->>G: allows(AdminActor, the account, account:products:turn-on)
  G-->>D: yes
  D->>DB: claim the command, under the account
  D->>UC: execute(command)
  UC->>St: turnOn(account, product)
  St->>TM: open the transaction, in that account
  TM->>DB: set app.account_id
  St->>DB: CommandWrites sets app.command_id, marks the row written
  St->>Repo: lock(account), its row selected for update until the commit
  alt no such account
    St-->>Ctl: NotFound, account.account.not_found, and the transaction rolls back
  end
  St->>St: account.turnOn(product)
  opt it changed something
    St->>Repo: update(account)
    Repo->>DB: the product's row inserted, and the trigger records it
  end
  St->>DB: commit
  St-->>UC: done
  UC-->>D: done
  D->>DB: store the result, marked done
  D-->>Ctl: done
  Ctl-->>C: 204
```
