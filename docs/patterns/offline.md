# Offline

What every endpoint does so a client can work offline, from the POS release on.

- Every create accepts an `id` chosen by the client, a UUIDv7; without one, the API makes it. An id
  already used in the account is refused.
- Any command can carry `Lume-Occurred-At`, when it was made. It becomes the command's `occurred_at`
  and the `occurredAt` of its events. It's refused with `command.occurred_at.invalid` if it's in the
  future or more than 7 days old. Without it, a command happened when it arrived.
- The offline sync endpoint, a batch of queued commands, is designed with the POS release.
