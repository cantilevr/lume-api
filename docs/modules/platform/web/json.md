# JSON

How requests and responses are read and written, configured once in `platform`.

| What | In JSON |
|---|---|
| Ids and other value classes (`AccountId`, `Email`, `FileKey`) | A plain string: `"0193..."` |
| `Module` | Its key: `"cellar"`, `"restaurant-apps"` |
| `Language` | `"pt"`, `"en"`, as a value and as a map's key: a translated text is `{"pt": "Tinto"}` |
| `Languages` | Its keys, in order: `["pt", "en"]` |
| `Money` | `{"cents": 1250, "currency": "EUR"}`: whole cents, never a decimal |
| Moments | ISO 8601, in UTC: `"2026-11-25T14:03:00Z"` |
| `Change` fields in a request | Missing is `Keep`, `null` is `Clear` |
| `Change` written out, as a command is for its hash | `{"change": "keep"}`, `{"change": "clear"}`, `{"change": "set", "value": ...}` |
| Field names | `camelCase` |

- A command's result is stored as JSON and read back for a retry with the same `Idempotency-Key`
  (see `patterns/commands.md`), so it must read back as it was written. A getter computed from other
  fields would be written out, then refused as an unknown field on the way back, so `listing`'s
  `TranslatedText` has none.
- A request with a field the API doesn't know is refused with `request.invalid` on that field, so a
  typo is never read as "keep".
- An empty string where a UUID is expected is malformed, `request.field.malformed`, as any value of
  the wrong type is, never read as `null`: an offer sent with `"id": ""` would otherwise count as a
  new one. `JsonConfig` makes Jackson refuse the empty string for every such scalar type.
- A response field with no value is sent as `null`, never left out, so every response has the same
  fields. That includes a page's `next` on the last page.
