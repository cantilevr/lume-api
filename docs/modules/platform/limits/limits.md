# Rate limits

How many calls each caller may make, so a loop in an agent, a script or a flood can't take the API
from everyone else. This is the API's half; Cloudflare's edge limits every request by IP before it
reaches the cluster, generously, as `lume-infra` sets it (`lume-backlog` doc-43, Rate limits).

```mermaid
classDiagram
  class LimitRule {
    <<enum>>
    PEOPLE
    AGENTS
    ANONYMOUS
    CLIENT_REGISTRATIONS
    AGENT_REFRESHES
    +Duration window
    +String tag
    +REFUSED$ lume.limit.refused
    +RULE_TAG$ rule
  }
  class LimitKey {
    +LimitRule rule
    +String key
  }
  class RateLimits {
    <<component>>
    +take(rule, key) Duration?
    +sweep() Int?
  }
  class LimitSettings {
    <<configuration>>
    +Int peoplePerMinute
    +Int agentsPerMinute
    +Int anonymousPerMinute
    +Int clientRegistrationsPerHour
    +Int agentRefreshesPerHour
    +limitOf(rule) Int
  }
  class LimitsConfig {
    <<configuration>>
  }
  class LimitFilter {
    +doFilter(request, response, chain)
  }
  class ClientAddress {
    <<object>>
    +of(request) String?
  }
  RateLimits ..> LimitSettings
  LimitsConfig ..> LimitSettings : binds lume.limits
  RateLimits ..> LimitKey
  LimitFilter ..> RateLimits : takes one call
  LimitFilter ..> CurrentCall : reads the actor
  LimitFilter ..> ClientAddress : the anonymous caller's
  LimitFilter ..> Problems : answers 429
```

## The rules

| Rule | Counts | Keyed by | Limit, by default |
|---|---|---|---|
| `PEOPLE` | Every request of a `PersonActor`, in any account or outside one | The person | 600 a minute (`lume.limits.people-per-minute`) |
| `AGENTS` | Every request of an `AgentActor`, every tool call | The agent's account, from its token, so an account's agents share one limit | 300 a minute (`lume.limits.agents-per-minute`) |
| `ANONYMOUS` | Every request of the `AnonymousActor` that came through Cloudflare, but those to `/oauth/token` and `/oauth/revoke` | The client's address | 120 a minute (`lume.limits.anonymous-per-minute`) |
| `CLIENT_REGISTRATIONS` | Each dynamic client registration, on top of `ANONYMOUS`, taken by the registration itself | The client's address | 100 an hour (`lume.limits.client-registrations-per-hour`) |
| `AGENT_REFRESHES` | Each refresh of an agent's tokens, taken by the refresh itself once it has found the token | The token's connection | 60 an hour (`lume.limits.agent-refreshes-per-hour`) |

- Hosted agents, such as Claude's and ChatGPT's, call from a few addresses for all their users, so an
  agent's own calls are never counted by address: its tool calls count by account, its refreshes by
  connection, and `/oauth/token` and `/oauth/revoke` aren't counted under `ANONYMOUS`. Nothing there
  can be guessed by repeating: a code is single-use and bound to its verifier, and a token is 256
  random bits. Cloudflare's edge still limits a flood from one address. Registration stays counted by
  address, at a limit a hosted agent's few addresses fit under; Claude uses a metadata document and
  doesn't register at all.
- A person is counted by who they are, never by an account named in the path: a path's account is
  whatever the caller writes, so keying on it would let one caller spread over made-up ids, or fill
  another account's count. An agent's account is its token's, which the caller can't choose.
- The `AdminActor` and the `SystemActor` aren't limited: the admin is lume itself, and the system
  makes no requests.
- The management port's health and metrics addresses aren't counted: `LimitFilter` is on the API's
  port only.
- `ClientAddress.of` reads `CF-Connecting-IP`. Cloudflare sets it on every request through the tunnel,
  overwriting whatever the client sent, and nothing outside the cluster reaches the API any other way,
  so it can't be forged from outside. An IPv4 address counts alone; an IPv6 address counts by its
  /64, since one household or server usually holds a whole /64 and could move through it.
- A request without `CF-Connecting-IP` came from inside the cluster, which `lume-infra`'s network
  policy narrows to `lume-cellar` (and the probes on the management port): it isn't limited by
  address. `lume-cellar` calls as the anonymous actor for every buyer at once, so counting it by its
  own address would throttle every seller's page together; buyers are limited at Cloudflare's edge
  on `cellar.lumeserve.com` instead.
- An anonymous request with a header that isn't an address is limited under the header's text, so
  a bad header can't escape the limit.
- `LimitFilter` takes `PEOPLE`, `AGENTS` and `ANONYMOUS` only. `AGENT_REFRESHES` is taken by Refresh
  tokens, keyed by the connection (see `modules/identity/use-cases/refresh-tokens.md`).
  `CLIENT_REGISTRATIONS` is taken by
  Register a client itself, through `RateLimits.take(CLIENT_REGISTRATIONS, address)`, the
  address from `ClientAddress.of`, after the request has passed `ANONYMOUS`; over it, the registration
  is refused as every 429 on `/oauth/...` is, below, and counts its refusal in `lume.limit.refused`
  itself (see `modules/identity/use-cases/register-client.md`). A registration with no address, from
  inside the cluster, takes nothing, as `ANONYMOUS` doesn't.

- Each limit is at least 1: `LimitSettings` refuses a smaller one when it's bound, so the API doesn't
  start with it, naming the setting.

## Counting

- `RateLimits` counts in memory, a sliding window per rule and key: the calls in the current window
  plus the previous window's, weighted by how much of it still falls within the last minute (or
  hour). `take` counts the call and answers nothing, or, when the call would go over, doesn't count
  it and answers how long until one more would fit, rounded up to the second, at least one.
- Counting in memory holds while the API runs as one replica, as it does. A second replica would let
  each count apart, doubling every limit; moving the counts somewhere every replica shares comes with
  it. A restart forgets every count, which errs on letting calls through.
- `sweep`, every minute (`lume.limits.sweep-cron`, which the tests turn off), drops the keys not used in two windows, so the counts hold only callers seen
  lately, and returns how many it dropped. It is a job, `sweep-limits`, locked at least 30 seconds,
  as every job that runs each minute is.
- The arithmetic is in whole milliseconds, so the wait it answers is exact: a call made after it fits.
- A test checks each rule's key and its window, with the test clock, and that one over the limit is
  refused with the time until the next fits.

## Over the limit

- `LimitFilter` runs right after `CallFilter`, once the actor is known, on every request of the API's
  port. Over the limit, it answers without running the request, through `Problems.answer`, as
  `CallFilter` answers its own refusals: a 429, `request.too_many`, with `retryAfter` in `params` and
  `Retry-After` in seconds.
- Every 429 on `/oauth/...`, whose callers read OAuth's errors (see `patterns/requests.md`), whether
  `LimitFilter` answers it, the registration or the refresh, is `Retry-After` in seconds and OAuth's body
  instead of a problem: `{"error": "temporarily_unavailable"}`. Its request line still shows the code
  `request.too_many`, as every refusal's does.
- On `/mcp` the 429 is the transport's answer to the request, before any tool runs: the agent's client
  sees it as the HTTP failure it is, and waits.
- Each refusal counts in `lume.limit.refused`, tagged with its `rule`, the rule's name in lower kebab
  case (`client-registrations`), so an alert or a dashboard sees
  who is being turned away. The key isn't a tag: an address or an account would make a series of
  each.
