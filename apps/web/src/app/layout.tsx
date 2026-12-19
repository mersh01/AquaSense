import { AquaSenseSessionProvider } from "@/components/providers/session-provider";
import type { Metadata } from "next";
import { Geist, Geist_Mono } from "next/font/google";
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

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return (
    <html lang="en">
      <body
        className={`${geistSans.variable} ${geistMono.variable} antialiased`}
      >
        <AquaSenseSessionProvider oidcEnabled={Boolean(process.env.AUTH_KEYCLOAK_ISSUER)}>
          {children}
        </AquaSenseSessionProvider>
      </body>
    </html>
  );
}
