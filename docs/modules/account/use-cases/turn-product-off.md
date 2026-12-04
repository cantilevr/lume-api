# Turn a product off

## What it does

lume turns a product off for an account. Turning off a product that's already off changes nothing, and
still succeeds. Turning a product off keeps its data, hidden; turning it back on brings it back (see `tenancy.md`).

## Who

`account:products:turn-off`, held only by the `AdminActor`.

## The endpoint

`DELETE /admin/accounts/{accountId}/products/{product}`, with no body. It answers 204.

## The command

`TurnProductOff.Command : Command<Unit>, ForAccount`, so it's claimed like any command. It carries no
`version`: it states a fact, which doesn't depend on what anyone saw.

```mermaid
classDiagram
  class TurnProductOff {
    <<CommandUseCase>>
    +permission PRODUCTS_TURN_OFF
    +execute(Command) Unit
  }
  class TurnProductOff_Command {
    +AccountId account
    +Module product
  }
  TurnProductOff ..> TurnProductOff_Command
  TurnProductOff --> AccountStore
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
  participant UC as TurnProductOff
  participant St as AccountStore
  participant TM as LumeTransactionManager
  participant Repo as AccountRepository
  participant DB as Postgres
  C->>Ctl: DELETE /admin/accounts/[accountId]/products/[product]
  Ctl->>Ctl: map the product to a Module, or refuse
  Ctl->>D: send(TurnProductOff.Command)
  D->>G: allows(AdminActor, the account, account:products:turn-off)
  G-->>D: yes
  D->>DB: claim the command, under the account
  D->>UC: execute(command)
  UC->>St: turnOff(account, product)
  St->>TM: open the transaction, in that account
  TM->>DB: set app.account_id
  St->>DB: CommandWrites sets app.command_id, marks the row written
  St->>Repo: lock(account), its row selected for update until the commit
  alt no such account
    St-->>Ctl: NotFound, account.account.not_found, and the transaction rolls back
  end
  St->>St: account.turnOff(product)
  opt it changed something
    St->>Repo: update(account)
    Repo->>DB: the product's row deleted, and the trigger records it
  end
  St->>DB: commit
  St-->>UC: done
  UC-->>D: done
  D->>DB: store the result, marked done
  D-->>Ctl: done
  Ctl-->>C: 204
```
