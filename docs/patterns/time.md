# Time

How moments and local times are kept, and which day something belongs to.

- A moment is an `Instant` in Kotlin and a `timestamptz` in Postgres, always UTC. The apps show it in
  the viewer's zone.
- A local time (opening hours, shifts, a booking's time) is a local date and time plus the venue's
  time zone, an IANA name such as `Europe/Lisbon` or `Atlantic/Azores`, set on the venue. Turning one
  into the other always goes through that zone.
- A venue's day changes at 05:00 local time: a moment between midnight and 05:00 belongs to the day
  before. Day totals, close-outs and "today" all follow it.
- Time is never read from the system clock: a `Clock` is injected everywhere, so tests set it.
