# notification: emails

Emails are written as React Email components, in `lume-api/emails/`, next to the code that sends them,
and built into templates the API fills.

| Email | Values |
|---|---|
| Sign-in | `name`, `link` |
| Invite | `name`, `accountName`, `link` |

- Each component takes its colours and sizes from `@cantilevr/lume-tokens`' TypeScript values, in hex
  and px, which every email client reads.
- Each component holds its copy in Portuguese and English, and placeholders for its values, such as
  `{{name}}` and `{{link}}`.
- `pnpm --dir emails build` runs `src/build.tsx`, which renders each email, per language, with React
  Email's `render`, and writes its HTML, its plain text (the heading kept as written, not in capitals)
  and its subject into `notification`'s
  resources: `templates/sign-in.pt.html`, `templates/sign-in.pt.txt`, `templates/sign-in.pt.subject`,
  and so on. React Email's `export` can't render one component per language or write a subject.
- CI builds them with `.github/actions/emails`, with the `read:packages` token for
  `@cantilevr/lume-tokens`, before `./gradlew check` and before each image is built; the check job
  also runs `pnpm --dir emails check` (Prettier and `tsc`).
- The built files aren't committed; the image's Gradle stage copies them in, so the image needs neither
  Node nor the token. Locally, `pnpm --dir emails install` (with a `read:packages` token in `~/.npmrc`
  for `@cantilevr/lume-tokens`), then `pnpm --dir emails build`, makes them before `./gradlew check`.
  Without them the API doesn't start: `MustacheEmailTemplates` loads every template when it starts.
- The API never runs JavaScript: `MustacheEmailTemplates` fills the built files. It escapes values
  in the HTML only; the plain text and the subject take them as they are.
- A test renders every email in both languages, so a missing placeholder or file fails CI.

## Their text

Both share one layout: lume, the heading, the text, the button, the link written out for when the
button doesn't work, a safety line, and a footer. `lume-tokens`' `font.sans` and colours; email
clients don't load Geist, so they show the system font it falls back to.

| Part | Sign-in, English | Sign-in, Portuguese |
|---|---|---|
| Subject | Your link to sign in to lume | O seu link para entrar no lume |
| Preview line | It works for 15 minutes. | Funciona durante 15 minutos. |
| Heading | Sign in to lume | Entrar no lume |
| Text | Hi {{name}}, use this button to sign in. It works once, for 15 minutes. | Olá {{name}}, use este botão para entrar. Funciona uma vez, durante 15 minutos. |
| Button | Sign in to lume | Entrar no lume |
| Under it | If the button doesn't work, copy this address into your browser: | Se o botão não funcionar, copie este endereço para o navegador: |
| Safety | If you didn't ask to sign in, ignore this email. | Se não pediu para entrar, ignore este email. |
| Footer | lume · You got this email because someone asked to sign in with this address. | lume · Recebeu este email porque alguém pediu para entrar com este endereço. |

| Part | Invite, English | Invite, Portuguese |
|---|---|---|
| Subject | You're invited to {{accountName}} on lume | Tem um convite para {{accountName}} no lume |
| Preview line | You can sign in now. | Já pode entrar. |
| Heading | Welcome to lume | Boas-vindas ao lume |
| Text | Hi {{name}}, you can now manage {{accountName}} on lume. Use this button to sign in. It works once, for 7 days. | Olá {{name}}, já pode gerir {{accountName}} no lume. Use este botão para entrar. Funciona uma vez, durante 7 dias. |
| Button | Sign in to lume | Entrar no lume |
| Under it | If the button doesn't work, copy this address into your browser: | Se o botão não funcionar, copie este endereço para o navegador: |
| Safety | If you weren't expecting this, ignore this email. | Se não estava à espera deste email, ignore-o. |
| Footer | lume · You got this email because you were given access to an account on lume. | lume · Recebeu este email porque recebeu um convite para uma conta no lume. |

Design: [sign-in](https://claude.ai/artifact/ACp8zsHfLyQ9AFe7f12HUs#email-sign-in), [invite](https://claude.ai/artifact/ACp8zsHfLyQ9AFe7f12HUs#email-invite).
