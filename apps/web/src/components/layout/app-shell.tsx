import { AuthNav } from "@/components/layout/auth-nav";
import Link from "next/link";
import type { ReactNode } from "react";

type AppShellProps = {
  children: ReactNode;
};

export function AppShell({ children }: AppShellProps) {
  return (
    <div className="min-h-screen bg-slate-50 text-slate-900">
      <header className="border-b border-slate-200 bg-white">
        <div className="mx-auto flex max-w-6xl items-center justify-between px-4 py-3">
          <Link href="/" className="font-semibold tracking-tight text-sky-800">
            AquaSense
          </Link>
          <nav className="flex items-center gap-4 text-sm">
            <Link
              href="/admin/organization"
              className="text-slate-600 hover:text-sky-800"
            >
              Organization
            </Link>
            <AuthNav />
          </nav>
        </div>
      </header>
      <main className="mx-auto max-w-6xl px-4 py-8">{children}</main>
    </div>
  );
}