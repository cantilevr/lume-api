# Money

How amounts are kept, and how VAT and rounding work.

- An amount is whole cents and a currency: a `bigint` and a `char(3)` in Postgres, and `Money` in
  Kotlin, in `shared`, which does all arithmetic. Never floating point. Euros only, for now.
- Prices are entered and stored with VAT included, as guests see them. Each line keeps its VAT rate,
  taken when the line is made, so a rate change never rewrites a past sale.
- Rounding is to the cent, half-up, done by `Money` only. Whether VAT is computed per line or per
  invoice is set by Invoicing, with the accountant.
