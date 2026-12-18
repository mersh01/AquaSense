"use client";

import { AuthNav } from "@/components/layout/auth-nav";
import { NotificationCenter } from "@/components/shared/notification-center";
import { ActiveTenantPicker } from "@/components/tenant/active-tenant-picker";
import { Menu } from "lucide-react";
import Link from "next/link";

export function AppHeaderNav({
  oidcEnabled = false,
  onToggleSidebar,
}: {
  oidcEnabled?: boolean;
  onToggleSidebar?: () => void;
}) {
  return (
    <header className="sticky top-0 z-30 border-b border-slate-200 bg-white/95 backdrop-blur">
      <div className="flex h-14 items-center justify-between gap-3 px-4 lg:px-6">
        <div className="flex items-center gap-3">
          {onToggleSidebar ? (
            <button
              type="button"
              onClick={onToggleSidebar}
              className="rounded-md p-1.5 text-slate-600 hover:bg-slate-100 lg:hidden"
              aria-label="Toggle navigation"
            >
              <Menu className="h-5 w-5" />
            </button>
          ) : null}
          <Link href="/" className="flex items-center gap-2 font-semibold tracking-tight text-sky-800">
            <span className="inline-flex h-7 w-7 items-center justify-center rounded-md bg-sky-700 text-xs font-bold text-white">
              AS
            </span>
            <span>AquaSense</span>
          </Link>
        </div>

        <div className="flex items-center gap-3">
          <div className="w-48 sm:w-64">
            <ActiveTenantPicker />
          </div>
          <NotificationCenter />
          <AuthNav oidcEnabled={oidcEnabled} />
        </div>
      </div>
    </header>
  );
}
