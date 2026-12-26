# lume-api

lume's API: every product's business rules and data, in Kotlin and Spring Boot. What lume is and plans
is in `lume-backlog`; this repo holds the API's code and its own docs, under `docs/`.

After cloning, run `git config core.hooksPath .githooks` once, so every commit is checked before it is
made (format, lint, compilation, the tests that aren't integration tests, `emails/` and `clients/`)
and commitlint checks its message. The first commit takes about 50 seconds, and one that changes no
Kotlin under 10. It needs JDK 25, Node 26, pnpm, and a token with `read:packages` for
`npm.pkg.github.com` in your `~/.npmrc`, for `@cantilevr/lume-tokens`.
