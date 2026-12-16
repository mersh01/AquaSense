import { AppHeaderNav } from "@/components/layout/app-header-nav";
import type { ReactNode } from "react";

type AppShellProps = {
  children: ReactNode;
};

export function AppShell({ children }: AppShellProps) {
  const oidcEnabled = Boolean(process.env.AUTH_KEYCLOAK_ISSUER);
  return (
    <div className="min-h-screen bg-slate-50 text-slate-900">
      <AppHeaderNav oidcEnabled={oidcEnabled} />
      <main className="mx-auto max-w-6xl px-4 py-8">{children}</main>
    </div>
  );
}