import { type Copy, type Language, Layout } from "./Layout.tsx";

export const inviteCopy: Record<Language, Copy> = {
  en: {
    subject: "You're invited to {{accountName}} on lume",
    preview: "You can sign in now.",
    heading: "Welcome to lume",
    body: "Hi {{name}}, you can now manage {{accountName}} on lume. Use this button to sign in. It works once, for 7 days.",
    button: "Sign in to lume",
    fallback: "If the button doesn't work, copy this address into your browser:",
    safety: "If you weren't expecting this, ignore this email.",
    footer: "lume · You got this email because you were given access to an account on lume.",
  },
  pt: {
    subject: "Tem um convite para {{accountName}} no lume",
    preview: "Já pode entrar.",
    heading: "Boas-vindas ao lume",
    body: "Olá {{name}}, já pode gerir {{accountName}} no lume. Use este botão para entrar. Funciona uma vez, durante 7 dias.",
    button: "Entrar no lume",
    fallback: "Se o botão não funcionar, copie este endereço para o navegador:",
    safety: "Se não estava à espera deste email, ignore-o.",
    footer: "lume · Recebeu este email porque recebeu um convite para uma conta no lume.",
  },
};

export function Invite({ language }: { language: Language }) {
  return <Layout language={language} copy={inviteCopy[language]} />;
}
