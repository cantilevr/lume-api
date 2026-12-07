# cellar: web

The controllers, and the request and response types they translate. Each controller builds a command or
query, with `Fields` collecting refusals, and sends it through the dispatcher.

```mermaid
classDiagram
  class WineController {
    +POST /accounts/[accountId]/cellar/wines
    +GET /accounts/[accountId]/cellar/wines
    +GET /accounts/[accountId]/cellar/wines/[wineId]
    +PUT /accounts/[accountId]/cellar/wines/[wineId]
    +DELETE /accounts/[accountId]/cellar/wines/[wineId]
    +PUT /accounts/[accountId]/cellar/wines/[wineId]/published
    +DELETE /accounts/[accountId]/cellar/wines/[wineId]/published
    +GET /accounts/[accountId]/cellar/suggestions
  }
  class WineFileController {
    +POST /accounts/[accountId]/cellar/wines/[wineId]/photo/upload
    +PUT /accounts/[accountId]/cellar/wines/[wineId]/photo
    +DELETE /accounts/[accountId]/cellar/wines/[wineId]/photo
    +POST /accounts/[accountId]/cellar/wines/[wineId]/sheet/upload
    +PUT /accounts/[accountId]/cellar/wines/[wineId]/sheet
    +DELETE /accounts/[accountId]/cellar/wines/[wineId]/sheet
  }
  class ImportController {
    +POST /accounts/[accountId]/cellar/imports/upload
    +POST /accounts/[accountId]/cellar/imports
    +GET /accounts/[accountId]/cellar/imports/[importId]
  }
  class SellerController {
    +GET /cellar/sellers/[address]
    +GET /cellar/sellers/[address]/wines
    +GET /cellar/sellers/[address]/wines/[wineId]
  }
```

## Requests

```mermaid
classDiagram
  class AddWineRequest {
    +String? producer
    +String? region
    +List~String~ grapes
    +Int? vintage
    +Int? alcohol
    +Map~String,String~? name
    +Map~String,String~? notes
    +List~OfferRequest~ offers
  }
  class ChangeWineRequest {
    +Long version
    +String? producer
    +String? region
    +List~String~ grapes
    +Int? vintage
    +Int? alcohol
    +Map~String,String~? name
    +Map~String,String~? notes
    +List~OfferRequest~ offers
  }
  class OfferRequest {
    +String? id
    +Map~String,String~? label
    +Int volumeMl
    +Int units
    +Money price
  }
  class VersionRequest {
    +Long version
  }
  class FileRequest {
    +Long version
    +String key
  }
  class PrepareUploadRequest {
    +String contentType
    +Long size
  }
  class StartImportRequest {
    +List~String~ keys
  }
  AddWineRequest --> OfferRequest
  ChangeWineRequest --> OfferRequest
```

- **`AddWineRequest` and `ChangeWineRequest` are the whole form,** the same fields, with `version`
  only in the second: a version sent when adding is an unknown field, and one missing when changing is
  malformed, as for any request. A field left empty clears what's there, since changing is a `PUT` of
  the whole wine, not a `PATCH`.
- **`name`, `notes` and `label`** are a `TranslatedText`: `{"pt": "...", "en": "..."}`. A language left
  out or blank is dropped; a key other than an account's language is refused with
  `language.invalid`.
- **`alcohol`** is in tenths of a percent, as the domain keeps it: `135` is 13.5%.
- **`OfferRequest`** has `volumeMl`, which `cellar` maps to `Quantity(volumeMl, ML)`, since a wine's
  offers are always in millilitres. An offer without an `id` is new; one with an id keeps it.
- **Publishing** is a `PUT` with `VersionRequest`. Unpublishing, removing a wine and removing its photo
  or sheet are a `DELETE` with `?version=`, as `patterns/requests.md` says.
- **`PrepareUploadRequest`** serves the photo, the sheet and import files. Each endpoint's fields refer
  to its own schemas in the spec: `catalogue.photo.content_type` and `catalogue.photo.size`,
  `cellar.sheet.*`, `cellar.import.*`, built from each kind's `FileRules`, so the client checks each
  against its own rules. `FileRequest`'s `key` is plain text.
- **`StartImportRequest`** takes 1 to 10 pending keys, each prepared on its own with `imports/upload`.

## Responses

```mermaid
classDiagram
  class WineResponse {
    +String id
    +String? producer
    +Map~String,String~? name
    +String? region
    +List~String~ grapes
    +Int? vintage
    +Int? alcohol
    +Map~String,String~? notes
    +List~OfferResponse~ offers
    +String? photoUrl
    +String? sheetUrl
    +String status
    +List~String~ missing
    +Long version
  }
  class OfferResponse {
    +String id
    +Map~String,String~? label
    +Int volumeMl
    +Int units
    +Money price
  }
  class SuggestionsResponse {
    +List~String~ values
  }
  class ImportResponse {
    +String id
    +String status
    +List~String~ wines
    +String? failure
  }
  class SellerResponse {
    +String name
    +String? logoUrl
    +String? whatsapp
    +FiltersResponse filters
  }
  class FiltersResponse {
    +List~String~ producers
    +List~String~ regions
    +List~String~ grapes
  }
  class PublicWineResponse {
    +String id
    +String producer
    +String name
    +String region
    +List~String~ grapes
    +Int? vintage
    +Int alcohol
    +String? notes
    +List~PublicOfferResponse~ offers
    +String? photoUrl
    +String? sheetUrl
  }
  class PublicOfferResponse {
    +String id
    +String? label
    +Int volumeMl
    +Int units
    +Money price
  }
  WineResponse --> OfferResponse
  SellerResponse --> FiltersResponse
  PublicWineResponse --> PublicOfferResponse
```

| Endpoint | Answers |
|---|---|
| Add a wine | 201, `WineResponse` |
| Change a wine, publish, unpublish, change or remove the photo or sheet | 200, `WineResponse` |
| Remove a wine | 204 |
| List the wines | `PageResponse<WineResponse>`, `WineResponsePage` in the spec, from `?after=`, `?limit=` and `?count=`; filters `?status=`, `?producer=`, `?region=`, `?grape=`. One order, so no `?sort=` |
| Suggest | `SuggestionsResponse`, from `?field=` (`producer`, `region` or `grape`) and `?prefix=`: at most 10 values; none for a blank prefix, in `cellar.pt_primary`'s order |
| Prepare an upload | 200, `UploadResponse`, as `account`'s |
| Start an import | 202, `ImportResponse` |
| Get an import | `ImportResponse` |
| Get a seller | `SellerResponse` |
| List a seller's wines | `PageResponse<PublicWineResponse>`, from `?after=` and `?limit=`; filters `?producer=`, `?region=`, `?grape=` |
| Get a seller's wine | `PublicWineResponse` |

- **The list answers whole wines,** the same response as getting one: Console's list shows the offers
  and what's missing.
- **`failure`** is a code Console translates: `cellar.import.unreadable` when the model failed three
  times, `cellar.import.no_wines` when it found none.
- **The public endpoints answer in one language,** the first of the account's languages that
  `Accept-Language` accepts, otherwise Portuguese. They say which with `Content-Language`, and send
  `Vary: Accept-Language`.
- **The public filters match exactly,** in `cellar.pt_primary`: lume-cellar sends back a value from
  `SellerResponse.filters`.
- The endpoints that accept a file (the photo, the sheet, starting an import) list
  `server.unavailable` among their codes, since they call R2.
- The public endpoints are in the `public` spec, so lume-cellar uses `@cantilevr/lume-api-client`,
  like Console.
- `CellarValueSchemas` declares the module's schemas from the domain's rules: `cellar.producer`,
  `cellar.region`, `cellar.grape`, `cellar.vintage`, `cellar.alcohol`, and the sheet's and import's
  file schemas. `catalogue`'s name, description, offer and photo schemas come from `CatalogueApi`'s
  copies of its rules.
