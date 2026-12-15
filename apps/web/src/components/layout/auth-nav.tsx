"use client";

import { signInAction, signOutAction } from "@/components/layout/auth-actions";
import { useSession } from "next-auth/react";

export function AuthNav() {
  const { data: session } = useSession();

  if (!session?.user) {
    return (
      <form action={signInAction}>
        <button type="submit" className="text-sm text-sky-700 hover:text-sky-900">
          Sign in
        </button>
      </form>
    );
  }

  const label = session.user.email ?? session.user.name ?? "Account";

  return (
    <form action={signOutAction} className="flex items-center gap-2">
      <span className="text-xs text-slate-500">{label}</span>
      <button type="submit" className="text-sm text-slate-600 hover:text-sky-800">
        Sign out
      </button>
    </form>
  );
}