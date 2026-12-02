import { mkdir, rm, writeFile } from "node:fs/promises";
import { join } from "node:path";
import { render } from "@react-email/render";
import type { ReactElement } from "react";
import { Invite, inviteCopy } from "./Invite.tsx";
import type { Copy, Language } from "./Layout.tsx";
import { SignIn, signInCopy } from "./SignIn.tsx";

const out = join(
  import.meta.dirname,
  "../../src/main/resources/com/lumeserve/api/notification/internal/adapter/templates",
);

const emails: {
  kind: string;
  copy: Record<Language, Copy>;
  email: (language: Language) => ReactElement;
}[] = [
  { kind: "sign-in", copy: signInCopy, email: (language) => <SignIn language={language} /> },
  { kind: "invite", copy: inviteCopy, email: (language) => <Invite language={language} /> },
];

const languages: Language[] = ["pt", "en"];

await rm(out, { recursive: true, force: true });
await mkdir(out, { recursive: true });
for (const { kind, copy, email } of emails) {
  for (const language of languages) {
    const base = join(out, `${kind}.${language}`);
    await writeFile(`${base}.html`, await render(email(language)));
    await writeFile(
      `${base}.txt`,
      await render(email(language), {
        plainText: true,
        htmlToTextOptions: { selectors: [{ selector: "h1", options: { uppercase: false } }] },
      }),
    );
    await writeFile(`${base}.subject`, copy[language].subject);
  }
}
