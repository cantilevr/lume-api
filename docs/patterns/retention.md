# Retention

What is deleted, when, and how, without leaving copies behind.

## Cleanups

- A cleanup is a job: an adapter in `adapter/job/` of the module that owns the data. On its schedule,
  it sends a command through the `Dispatcher`, account by account, as the System actor, which holds
  only the permissions jobs need. `platform`'s own tables, its events and the command log, are kept
  by `platform`'s jobs directly (see `modules/platform/jobs/jobs.md`).
- Each job takes a lock in Postgres before running (ShedLock), so it runs once even while two copies
  of the API overlap during a deploy.
- A command that deletes for retention, or to erase someone's data on request, also deletes every
  change row about the rows it deleted, in the same transaction: the old ones and those its own
  deletion wrote. It calls `platform`'s `ChangeHistory.erase(account, table, ids)` right after its
  delete, in its writing transaction; that calls `platform.erase_changes`, the one function that may
  delete change rows, and only those of rows already gone, in the current account (see
  `modules/platform/persistence/persistence.md`, Erasing history). Only its own log entry stays, with
  nothing about anyone.

## How long things are kept

How long customer data is kept (the waiting list, PINs, staff, bookings, invoices) is set in
`lume-backlog`'s Legal and compliance document. Each period is a job in the module that owns the data,
written with that module. The API's own data:

| What | Kept |
|---|---|
| The command log, with each command's result | 90 days, then deleted whole, account by account |
| A claim left running | Taken over by a retry after 1 minute; deleted with the log after 90 days |
| Delivered events | 90 days |
| Undelivered events | Until delivered |
| Magic links | A day after dying: being used, cancelled or expired, or going a day without being issued |
| Sessions | 30 days after ending |
| OAuth authorizations | A day after dying: used, denied, expired unanswered, or approved and never redeemed once their code expires |
| OAuth tokens | A day after expiring: an access token after its hour, a rotated refresh token after its own 30 days, so a reuse is still caught until then. A connection's latest refresh token stays with it while it lasts |
| Connections | 30 days after ending or going inactive (30 days without use), with their tokens. As any retention delete, with their change rows |
| OAuth clients | Registered ones, and those read from a metadata document, after 90 days unused, once no connection, nor any authorization still kept, names them. An authorization started with it keeps it until that authorization is deleted, a day after dying |
| Cellar's imports | 30 days after finishing. Their change rows go with the command log, after 90 days: an import holds no personal data, so its deletion doesn't need its history erased. The seller's files at the first daily sweep after the import finishes, once they're a day old |

## Closing an account

An account is closed by lume, through an admin endpoint, or by one of its owners.

```mermaid
stateDiagram-v2
  [*] --> Open: invited
  Open --> Closed: closed by lume or an owner
  Closed --> Open: reopened within 30 days
  Closed --> Purged: 30 days pass
  Purged --> [*]
  note right of Closed: only the export and reopening pass
```

- For 30 days, the dispatcher lets through only the export and reopening. Everything else is refused
  with a 403, `account.closed`, and listeners' and jobs' commands for it are skipped quietly.
  Reopening brings everything back as it was.
- After 30 days, `account`'s job purges it as System, in one transaction:
  1. every row with its `account_id`, in every schema, children before parents;
  2. its command log, and its events, found by the `accountId` in their header;
  3. the account itself;
  4. the people left with no membership in any account, with their sessions and links.
- Backups age out 7 days later.
