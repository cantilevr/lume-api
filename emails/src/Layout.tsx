import { color, font, radius, size } from "@cantilevr/lume-tokens";
import {
  Body,
  Button,
  Container,
  Head,
  Heading,
  Hr,
  Html,
  Link,
  Preview,
  Section,
  Text,
} from "react-email";

export type Language = "pt" | "en";

export type Copy = {
  subject: string;
  preview: string;
  heading: string;
  body: string;
  button: string;
  fallback: string;
  safety: string;
  footer: string;
};

const link = "{{link}}";

export function Layout({ language, copy }: { language: Language; copy: Copy }) {
  const lang = language === "pt" ? "pt-PT" : "en-GB";
  return (
    <Html lang={lang}>
      <Head />
      <Preview>{copy.preview}</Preview>
      <Body
        lang={lang}
        style={{
          backgroundColor: color.muted,
          fontFamily: font.sans,
          margin: 0,
          padding: "24px 0",
        }}
      >
        <Container
          style={{
            backgroundColor: color.background,
            maxWidth: "480px",
            padding: "32px",
            borderRadius: radius.base,
            border: `1px solid ${color.border}`,
          }}
        >
          <Text
            style={{
              color: color.foreground,
              fontSize: "16px",
              fontWeight: 600,
              margin: "0 0 24px",
            }}
          >
            lume
          </Text>
          <Heading
            as="h1"
            style={{
              color: color.foreground,
              fontSize: "22px",
              fontWeight: 600,
              margin: "0 0 12px",
            }}
          >
            {copy.heading}
          </Heading>
          <Text
            style={{
              color: color.foreground,
              fontSize: "15px",
              lineHeight: "24px",
              margin: "0 0 24px",
            }}
          >
            {copy.body}
          </Text>
          <Section style={{ margin: "0 0 24px" }}>
            <Button
              href={link}
              style={{
                backgroundColor: color.primary,
                color: color.primaryForeground,
                borderRadius: radius.base,
                fontSize: "15px",
                fontWeight: 600,
                lineHeight: size.controlTouch,
                padding: "0 20px",
                display: "inline-block",
              }}
            >
              {copy.button}
            </Button>
          </Section>
          <Text
            style={{
              color: color.mutedForeground,
              fontSize: "13px",
              lineHeight: "20px",
              margin: "0 0 4px",
            }}
          >
            {copy.fallback}
          </Text>
          <Link
            href={link}
            style={{
              color: color.foreground,
              fontSize: "13px",
              lineHeight: "20px",
              wordBreak: "break-all",
            }}
          >
            {link}
          </Link>
          <Text
            style={{
              color: color.mutedForeground,
              fontSize: "13px",
              lineHeight: "20px",
              margin: "24px 0 0",
            }}
          >
            {copy.safety}
          </Text>
          <Hr style={{ borderColor: color.border, margin: "24px 0 16px" }} />
          <Text
            style={{
              color: color.mutedForeground,
              fontSize: "12px",
              lineHeight: "18px",
              margin: 0,
            }}
          >
            {copy.footer}
          </Text>
        </Container>
      </Body>
    </Html>
  );
}
