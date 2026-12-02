import { type Copy, type Language, Layout } from "./Layout.tsx";

export const signInCopy: Record<Language, Copy> = {
  en: {
    subject: "Your link to sign in to lume",
    preview: "It works for 15 minutes.",
    heading: "Sign in to lume",
    body: "Hi {{name}}, use this button to sign in. It works once, for 15 minutes.",
    button: "Sign in to lume",
    fallback: "If the button doesn't work, copy this address into your browser:",
    safety: "If you didn't ask to sign in, ignore this email.",
    footer: "lume · You got this email because someone asked to sign in with this address.",
  },
  pt: {
    subject: "O seu link para entrar no lume",
    preview: "Funciona durante 15 minutos.",
    heading: "Entrar no lume",
    body: "Olá {{name}}, use este botão para entrar. Funciona uma vez, durante 15 minutos.",
    button: "Entrar no lume",
    fallback: "Se o botão não funcionar, copie este endereço para o navegador:",
    safety: "Se não pediu para entrar, ignore este email.",
    footer: "lume · Recebeu este email porque alguém pediu para entrar com este endereço.",
  },
};

export function SignIn({ language }: { language: Language }) {
  return <Layout language={language} copy={signInCopy[language]} />;
}
