# Get a seller

## What it does

A buyer opens a seller's shared link. The API answers what the page's header and filters need: the
seller's name, logo, WhatsApp and languages, and the producers, regions and grapes of their published wines.

## Who

`cellar:sellers:view`, held by the anonymous actor, and so by everyone.

## The endpoint

`GET /cellar/sellers/{address}`. It answers 200 with `SellerResponse`.

## The query

`GetSeller.Query : Query<SellerView>`, with the address as typed in the link, a `String`:
`AccountApi.byAddress` reads it, so an invalid address is a 404, never a 422. It isn't `ForAccount`, so the dispatcher
makes no product check; `SellerReader.resolve` does.

```mermaid
classDiagram
  class GetSeller {
    <<QueryUseCase>>
    +permission SELLERS_VIEW
    +execute(Query) SellerView
  }
  class GetSeller_Query {
    +String address
  }
  GetSeller ..> GetSeller_Query
  GetSeller --> SellerReader
  GetSeller --> WineReader : filters
```

## Refusals

| Status | Code | When |
|---|---|---|
| 404 | `cellar.seller.not_found` | No account has the address, it isn't a valid address, or the account has Cellar off |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant L as lume-cellar
  participant D as Dispatcher
  participant UC as GetSeller
  participant SR as SellerReader
  participant A as AccountApi
  participant Rd as WineReader
  L->>D: GET /cellar/sellers/[address], as the anonymous actor, through SellerController
  D->>D: cellar:sellers:view, held by everyone, and no product check without an account
  D->>UC: execute(query)
  UC->>SR: resolve(address)
  SR->>A: byAddress(address), outside any account
  SR->>A: get(account): name, logo, WhatsApp, products
  alt no account, or Cellar off
    UC-->>L: 404 cellar.seller.not_found
  end
  UC->>Rd: filters(account), over published wines, in that account
  UC-->>L: 200, SellerResponse
```
