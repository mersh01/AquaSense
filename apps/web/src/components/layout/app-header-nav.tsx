"use client";

import { AdminNav } from "@/components/layout/admin-nav";
import { AuthNav } from "@/components/layout/auth-nav";
import { ActiveTenantPicker } from "@/components/tenant/active-tenant-picker";
import Link from "next/link";

export function AppHeaderNav({ oidcEnabled = false }: { oidcEnabled?: boolean }) {
  return (
  <header className="border-b border-slate-200 bg-white">
    <div className="mx-auto max-w-6xl px-4 py-3">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <Link href="/" className="font-semibold tracking-tight text-sky-800">
          AquaSense
        </Link>
        <div className="min-w-[12rem] flex-1 sm:max-w-xs">
          <ActiveTenantPicker />
        </div>
        <nav className="flex items-center gap-4 text-sm">
          <AdminNav />
          <Link href="/portal" className="text-slate-700 hover:text-sky-700">
            Portal
          </Link>
          <AuthNav oidcEnabled={oidcEnabled} />
        </nav>
      </div>
    </div>
  </header>
  );
}