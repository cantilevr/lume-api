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
- The build runs React Email's export, with Node, and writes each email, per language, as HTML and plain
  text, with its subject, into `notification`'s resources: `templates/sign-in.pt.html`,
  `templates/sign-in.pt.txt`, and so on.
- The API never runs JavaScript: `MustacheEmailTemplates` fills the built files.
- A test renders every email in both languages, so a missing placeholder or file fails CI.
