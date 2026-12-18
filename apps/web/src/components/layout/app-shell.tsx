"use client";

import { AppHeaderNav } from "@/components/layout/app-header-nav";
import { SidebarNav } from "@/components/layout/sidebar-nav";
import { X } from "lucide-react";
import { useState, type ReactNode } from "react";

type AppShellProps = {
  children: ReactNode;
};

function isOidcEnabledForUi(): boolean {
  const flag = process.env.NEXT_PUBLIC_OIDC_ENABLED;
  if (flag === "true") {
    return true;
  }
  if (flag === "false") {
    return false;
  }
  return Boolean(process.env.NEXT_PUBLIC_AUTH_KEYCLOAK_ISSUER);
}

export function AppShell({ children }: AppShellProps) {
  const oidcEnabled = isOidcEnabledForUi();
  const [mobileNavOpen, setMobileNavOpen] = useState(false);

  return (
    <div className="min-h-screen bg-slate-50 text-slate-900">
      <AppHeaderNav
        oidcEnabled={oidcEnabled}
        onToggleSidebar={() => setMobileNavOpen((prev) => !prev)}
      />

      <div className="mx-auto flex max-w-[1440px]">
        <aside className="hidden w-60 shrink-0 border-r border-slate-200 bg-white lg:block">
          <div className="sticky top-14 max-h-[calc(100vh-3.5rem)] overflow-y-auto">
            <SidebarNav />
          </div>
        </aside>

        {mobileNavOpen ? (
          <div className="fixed inset-0 z-40 flex lg:hidden">
            <div
              className="fixed inset-0 bg-slate-900/40"
              onClick={() => setMobileNavOpen(false)}
              aria-hidden="true"
            />
            <aside className="relative z-10 flex w-64 flex-col border-r border-slate-200 bg-white shadow-xl">
              <div className="flex h-14 items-center justify-between border-b border-slate-200 px-4">
                <span className="font-semibold text-sky-800">AquaSense</span>
                <button
                  type="button"
                  onClick={() => setMobileNavOpen(false)}
                  className="rounded-md p-1 text-slate-500 hover:bg-slate-100"
                  aria-label="Close navigation"
                >
                  <X className="h-5 w-5" />
                </button>
              </div>
              <div className="flex-1 overflow-y-auto">
                <SidebarNav onNavigate={() => setMobileNavOpen(false)} />
              </div>
            </aside>
          </div>
        ) : null}

        <main className="min-w-0 flex-1 px-4 py-6 lg:px-8">{children}</main>
      </div>
    </div>
  );
}
