# cellar: web

The controllers, and the request and response types they translate. Each controller builds a command or
query, with `Fields` collecting refusals, and sends it through the dispatcher. `WineForm` builds a
wine's facts from either form, through `WineFormRequest`, the fields `AddWineRequest` and
`ChangeWineRequest` share, with the clock's year for the vintage; and its `NewListing` when adding,
or `listing`'s `ListingInput` when changing.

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
    +GET /accounts/[accountId]/cellar/named-only-in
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
    +GET /cellar/sellers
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
    +List~NewOfferRequest~ offers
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
  class NewOfferRequest {
    +Map~String,String~? label
    +Int volumeMl
    +Int units
    +Money price
  }
  class OfferRequest {
    +UUID? id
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
  class PreparePhotoUploadRequest {
    +String contentType
    +Long size
  }
  class PrepareSheetUploadRequest {
    +String contentType
    +Long size
  }
  class PrepareImportUploadRequest {
    +String contentType
    +Long size
  }
  class StartImportRequest {
    +List~String~ keys
  }
  class WineFiltersRequest {
    +WineStatus? status
    +String? producer
    +String? region
    +String? grape
    +query() WineQuery
  }
  class PublicWineFiltersRequest {
    +String? producer
    +String? region
    +String? grape
    +List~String~? ids
    +trimmed() PublicWineFiltersRequest
  }
  AddWineRequest --> NewOfferRequest
  ChangeWineRequest --> OfferRequest
```

- **`AddWineRequest` and `ChangeWineRequest` are the whole form,** the same fields, with `version`
  only in the second: a version sent when adding is an unknown field, and one missing when changing is
  malformed, as for any request. A field left empty clears what's there, since changing is a `PUT` of
  the whole wine, not a `PATCH`.
- **`name`, `notes` and `label`** are a `TranslatedText`: `{"pt": "...", "en": "..."}`. A language left
  out or blank is dropped. A key that isn't `pt` or `en` is refused with `language.invalid`, and one
  the account doesn't have with `listing.language.unused`, since Console shows only the account's.
- **`alcohol`** is in tenths of a percent, as the domain keeps it: `135` is 13.5%.
- **`OfferRequest`** has `volumeMl`, which `cellar` maps to `Quantity(volumeMl, ML)`, since a wine's
  offers are always in millilitres. An offer without an `id` is new; one with an id keeps it. An `id`
  that isn't a UUID is malformed, as a missing `version` is.
  `NewOfferRequest`, an added wine's, is the same without the `id`: a new wine's offers are all new,
  so an id sent when adding is an unknown field, as a version is. They map to `listing`'s `NewOffer`
  and `OfferInput`.
- **Publishing** is a `PUT` with `VersionRequest`. Unpublishing, removing a wine and removing its photo
  or sheet are a `DELETE` with `?version=`, as `patterns/requests.md` says.
- **One request type per kind of file,** `PreparePhotoUploadRequest`, `PrepareSheetUploadRequest` and
  `PrepareImportUploadRequest`, since each class is one schema in the spec and each refers to its own
  rules: `listing.photo.content_type` and `listing.photo.size`, `cellar.sheet.*` and
  `cellar.import.*`, built from each kind's `FileRules`. `FileRequest`'s `key` is plain text.
- **`StartImportRequest`** takes 1 to 10 pending keys, each prepared on its own with `imports/upload`.
- **`WineFiltersRequest`** holds the wine list's filters, bound from the query string and kept as
  separate query parameters in the spec by springdoc's `@ParameterObject`. `query()` turns it into a
  `WineQuery`, trimming `producer`, `region` and `grape`, as stored values are, and taking a blank
  one as left out. A `status` that isn't `DRAFT` or `PUBLISHED` is malformed, as any query value of
  the wrong type is.
- **`PublicWineFiltersRequest`** is a seller's catalogue's filters, the same three trimmed the same
  way, without `status`: the catalogue holds only published wines, so a `?status=` there is ignored,
  as any undeclared parameter. Its `ids` are bound as strings, and `SellerController` parses each on
  its own, so an id that isn't a UUID is malformed on its place, `ids[i]`, every such one listed,
  rather than on `ids` as a whole; then more than 50 is `cellar.ids.too_many` on `ids`. The spec
  still says an array of `uuid`, with `maxItems` 50. With `ids`, the controller doesn't read `after`
  and `limit` as paging: it passes a first page, which `page` ignores.
- **The suggestions' `?field=`** is a `SuggestionField`, bound by its `key` with
  `SuggestionFieldEditor`, which `WineController` registers in an `@InitBinder`. An editor, not a
  `Converter`: when a converter fails, Spring falls back to `Enum.valueOf` and would take `PRODUCER`;
  an editor's failure is final, so anything but `producer`, `region` or `grape` is malformed on
  `field`. The spec lists the three keys.
- **The count's `?language=`** is `shared`'s `Language`, bound by its `key` with `LanguageEditor`,
  registered in the same `@InitBinder`, for the same reason: anything but `pt` or `en` as written,
  `EN` included, or left out, is malformed on `language`. The spec's parameter refers to `language`.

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
  class NamedOnlyInResponse {
    +Long total
  }
  class ImportResponse {
    +String id
    +String status
    +String startedAt
    +List~WineResponse~ wines
    +String? failure
  }
  class SellerResponse {
    +String name
    +String? logoUrl
    +String? whatsapp
    +List~String~ languages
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
    +String? region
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
| Suggest | `SuggestionsResponse`, from `?field=` (`producer`, `region` or `grape`) and `?prefix=`: at most 10 values, in `cellar.pt_primary`'s order. The prefix is trimmed; none for a blank one, or one over 120 characters |
| Count the wines named only in a language | `NamedOnlyInResponse`, from `?language=` (`pt` or `en`): `total`, how many published wines have their name only in that language, named and typed as a page's total |
| Prepare an upload | 200, `UploadResponse`, `platform`'s, the one schema preparing a logo answers too |
| Start an import | 202, `ImportResponse` |
| Get an import | `ImportResponse` |
| Get a seller | `SellerResponse` |
| List a seller's wines | `PageResponse<PublicWineResponse>`, from `?after=` and `?limit=`; filters `?producer=`, `?region=`, `?grape=`, and `?ids=`, up to 50, for the cart, which combine with the others; with `?ids=`, `?after=` and `?limit=` are ignored, `next` is `null`, and the answer is in the list's order, not the order asked |
| Get a seller's wine | `PublicWineResponse` |

- **The list answers whole wines,** the same response as getting one: Console's list shows the offers
  and what's missing.
- **`ImportResponse.wines`** are the drafts it made, whole, as listing the wines answers each, in the
  list's order, unpaged: 200 at most. Starting an import answers none yet.
- **`failure`** is a code Console translates: `cellar.import.unreadable` when the model failed three
  times, `cellar.import.no_wines` when it found none, `cellar.import.too_much` when the files held
  more than 200,000 characters of text, `cellar.import.already_listed` when every wine it found is
  already in the catalogue, or the same as another it found.
- **`startedAt`** is when the import started, so Console tells a seller when a run is taking longer
  than usual.
- **The public wine endpoints answer in one language,** the first of the account's languages that
  `Accept-Language` accepts, otherwise the account's main one. They say which with `Content-Language`, and send
  `Vary: Accept-Language`. `AcceptedLanguages` reads the header: its languages in order of `q`, those
  with `q=0` left out, each by its primary tag. A header it can't read counts as none, never a
  refusal: a buyer's browser wrote it, not the buyer.
- **`GET /cellar/sellers`** answers `PageResponse<String>`, `StringPage` in the spec, named after
  its item type as every page is (see `platform/web/paging.md`): the addresses, from `?after=` and
  `?limit=`, up to 200 a page.
- **`SellerResponse.languages`** are the seller's languages, the main one first: lume-cellar shows its
  language switch only when there are two, and writes the cart's message to the seller in the first.
- **The public filters match a whole value, case and accents ignored,** in `cellar.pt_primary`:
  lume-cellar sends back a value from `SellerResponse.filters`.
- The endpoints that accept a file (the photo, the sheet, starting an import) list
  `server.unavailable` among their codes, since they call R2.
- The public endpoints are in the `public` spec, so lume-cellar uses `@cantilevr/lume-api-client`,
  like Console. lume-cellar renders its pages on its own server and calls the API from there, which
  also gives WhatsApp's link previews a page to read; browsers never call the API from
  `cellar.lumeserve.com`, so CORS stays as it is.
- `CellarValueSchemas` declares the module's schemas from the domain's rules, with the sheet's and
  import's file schemas, and `CellarValueSchemasTest` checks their codes against the rules the domain
  refuses with (see `platform/web/openapi.md`):

  | Value type | Schema | Rules |
  |---|---|---|
  | A wine's `Producer` and `Region` | `cellar.producer`, `cellar.region` | `maxLength: 120` |
  | A wine's `Grape` | `cellar.grape` | `minLength: 1`, `maxLength: 120` |
  | A wine's `Grapes` | `cellar.grapes` | `array` of `cellar.grape`, `maxItems: 10`, `Grapes.MAX` |
  | A wine's `Vintage` | `cellar.vintage` | `integer`, `minimum: 1800`, its maximum, this year, the API's alone; code `too_small`: `cellar.vintage.invalid` |
  | A wine's `Alcohol`, in tenths of a percent | `cellar.alcohol` | `integer`, `minimum: 0`, `maximum: 250`; codes `too_small` and `too_large`: `cellar.alcohol.invalid` |
  | A wine's sheet's type | `cellar.sheet.content_type` | `application/pdf`, from `Wine.SHEET_RULES` |
  | A wine's sheet's size | `cellar.sheet.size` | `maximum: 10485760`, from `Wine.SHEET_RULES` |

  The request's `grapes` refers to `cellar.grapes`. Its `name`, `notes`, offers'
  `label`, `units`, `volumeMl` and `price` refer to `listing`'s schemas, which `listing` declares.
  Its `offers` has no schema of its own, since an added wine's and a changed wine's offers differ:
  each request writes on its field `maxItems` 20, `ListingRules.OFFERS_MAX`, and `x-value-type:
  listing.offers`, `ListingRules.OFFERS` (see `platform/web/openapi.md`). No grape twice, case and
  accents ignored, isn't in the spec, since `uniqueItems` is exact: it's the API's alone.
- A controller lists among its refusals the `listing` codes its use cases can answer, from
  `ListingCodes`, whose `const val`s `@Refuses` can take.
