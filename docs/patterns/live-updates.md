# Live updates

How devices see changes as they happen.

- Devices get changes live through Server-Sent Events, fed by events after they commit.
- A stream sends notices, never data: what changed, by module, kind and id. The app refetches it with
  an ordinary query, so permissions and products are checked as for any read.
- After a dropped connection, the app refetches its screen; past notices are not stored or replayed.
- The streams themselves (who subscribes to what) are designed with the Floor release.
