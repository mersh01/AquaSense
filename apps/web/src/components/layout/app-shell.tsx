"use client";

import { useOidcEnabled, useSessionExpired } from "@/components/providers/session-provider";
import { LoadingState } from "@/components/shared/feedback";
import { ActiveMemberships, useActiveTenantId, useTenantMemberships } from "@/lib/hooks/use-tenant";
import { X } from "lucide-react";
import { useTranslations } from "next-intl";
import { useSession } from "next-auth/react";
import { Suspense, useRef, type ReactNode } from "react";
import { AppHeaderNav } from "./app-header-nav";
import { Brand } from "./brand";
import { SidebarNav } from "./sidebar-nav";
import { SignIn } from "./sign-in";

export function AppShell({ children, online }: { children: ReactNode; online?: boolean }) {
  const t = useTranslations();
  const oidc = useOidcEnabled();
  const session = useSession();
  const expired = useSessionExpired();
  const signedIn = Boolean(session.data?.subject) && !expired;
  const memberships = useTenantMemberships(oidc && signedIn);

  if (oidc && session.status === "loading") {
    return <main className="grid min-h-dvh place-items-center"><LoadingState label={t("common.opening")} /></main>;
  }
  if (oidc && !signedIn) {
    return (
      <Suspense fallback={<main className="grid min-h-dvh place-items-center"><LoadingState label={t("common.opening")} /></main>}>
        <SignIn online={online} expired={expired} />
      </Suspense>
    );
  }
  if (oidc && memberships.isLoading) {
    return <main className="grid min-h-dvh place-items-center"><LoadingState label={t("common.loadingMemberships")} /></main>;
  }

  const active = memberships.isSuccess ? memberships.data : [];
  return (
    <ActiveMemberships.Provider value={oidc ? new Set(active.map((m) => m.tenantId)) : null}>
      <Workspace>{children}</Workspace>
    </ActiveMemberships.Provider>
  );
}

function Workspace({ children }: { children: ReactNode }) {
  const t = useTranslations();
  const oidc = useOidcEnabled();
  const tenantId = useActiveTenantId();
  const nav = useRef<HTMLDialogElement>(null);
  return (
    <>
      <a href="#workspace" className="sr-only z-50 bg-white p-3 focus:not-sr-only focus:fixed">{t("common.skipToContent")}</a>
      <AppHeaderNav oidcEnabled={oidc} onToggleSidebar={() => nav.current?.showModal()} />
      <div className="mx-auto flex max-w-[1680px]">
        <aside className="sticky top-16 hidden h-[calc(100dvh-4rem)] w-60 shrink-0 overflow-y-auto border-r border-slate-200 bg-white lg:block">
          <SidebarNav />
        </aside>
        <dialog ref={nav} aria-label={t("common.workspaceNavigation")} className="m-0 h-dvh max-h-none w-72 p-0 shadow-xl">
          <div className="sticky top-0 flex h-16 items-center justify-between border-b bg-white px-4">
            <Brand />
            <button className="p-2" onClick={() => nav.current?.close()} aria-label={t("common.closeNavigation")}><X size={20} /></button>
          </div>
          <SidebarNav onNavigate={() => nav.current?.close()} />
        </dialog>
        {/* Drop tenant-local drafts, drawers, filters and non-query state on a switch. */}
        <main id="workspace" key={tenantId ?? "none"} className="min-w-0 flex-1 px-4 py-6 sm:px-6 lg:p-8">
          {children}
        </main>
      </div>
    </>
  );
}
