# listing: web

`listing` has no controller: a product's controller takes a listing's fields in its own requests. Its
web layer is the spec schemas of its value types, which those fields refer to
(`@field:Schema(ref = ...)`), so the generated client checks them as the API does (see
`platform/web/openapi.md`).

- `ListingValueSchemas`, in `adapter/web/`, declares them as beans, from the domain's rules, and
  `ListingValueSchemasTest` checks their codes against the rules the domain refuses with:

  | Value type | Schema | Rules |
  |---|---|---|
  | A listing's name, description and offer label, `TranslatedText` | `listing.name`, `listing.description`, `listing.label` | `maxLength`: 120, 2000, 80; their `too_long` codes, `listing.name.too_long` and the others, are `ListingErrors`' own |
  | An offer's units | `listing.offer.units` | `integer`, `minimum: 1`; code `too_small`: `listing.offer.units_invalid` |
  | An offer's volume in millilitres, `Quantity` | `listing.offer.volume` | `integer`, `minimum: 1`; code `too_small`: `listing.quantity.invalid` |
  | An offer's price, `Money` above zero | `listing.offer.price`, its fields `listing.offer.price.cents` and `listing.offer.price.currency` | `money`'s, built by `ValueSchemas.moneyOf`, with `cents` at `minimum: 1`; code `too_small`: `listing.offer.price_invalid` |

- The offers have no schema of their own: a product's request writes, on its `offers` field, their
  `maxItems`, `ListingRules.OFFERS_MAX`, and their value type, `x-value-type: listing.offers`,
  `ListingRules.OFFERS`, so a 21st offer is `listing.offers.too_many`. `ListingValueSchemasTest`
  checks that code is `ListingCodes.OFFERS_TOO_MANY` (see `platform/web/openapi.md`).
- The photo's `listing.photo.content_type` and `listing.photo.size` come with the photo.
