import { I18nProvider } from "@/components/providers/i18n-provider";
import { AquaSenseSessionProvider } from "@/components/providers/session-provider";
import { DEFAULT_LOCALE, LANGUAGE_COOKIE, loadMessages, normalizeLocale } from "@/i18n/messages";
import type { Metadata } from "next";
import { Geist, Geist_Mono } from "next/font/google";
import { cookies } from "next/headers";
import "./globals.css";

const geistSans = Geist({
  variable: "--font-geist-sans",
  subsets: ["latin"],
});

const geistMono = Geist_Mono({
  variable: "--font-geist-mono",
  subsets: ["latin"],
});

export const metadata: Metadata = {
  title: "AquaSense — Smart Water Management Platform",
  description: "Multi-tenant National Smart Water Management ERP",
};

// The BFF reads the issuer at runtime; use the same mode even after a build is promoted.
export const dynamic = "force-dynamic";

export default async function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  const store = await cookies();
  const locale = normalizeLocale(store.get(LANGUAGE_COOKIE)?.value) ?? DEFAULT_LOCALE;
  const messages = await loadMessages(locale);
  return (
    <html lang={locale}>
      <body
        className={`${geistSans.variable} ${geistMono.variable} antialiased`}
      >
        <AquaSenseSessionProvider oidcEnabled={Boolean(process.env.AUTH_KEYCLOAK_ISSUER)}>
          <I18nProvider initialLocale={locale} initialMessages={messages}>
            {children}
          </I18nProvider>
        </AquaSenseSessionProvider>
      </body>
    </html>
  );
}
