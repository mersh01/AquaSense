"use client";

import { signIn, signOut, useSession } from "next-auth/react";

export function AuthNav({ oidcEnabled = false }: { oidcEnabled?: boolean }) {
  const { data: session } = useSession();

  if (!oidcEnabled) {
    return (
      <span className="rounded bg-slate-100 px-2 py-0.5 text-xs text-slate-600">
        Dev mode
      </span>
    );
  }

  if (!session?.user) {
    return (
      <button
        type="button"
        onClick={() => void signIn("keycloak")}
        className="text-sm text-sky-700 hover:text-sky-900"
      >
        Sign in
      </button>
    );
  }

  const label = session.user.email ?? session.user.name ?? "Account";

  return (
    <div className="flex items-center gap-2">
      <span className="text-xs text-slate-500">{label}</span>
      <button
        type="button"
        onClick={() => void signOut()}
        className="text-sm text-slate-600 hover:text-sky-800"
      >
        Sign out
      </button>
    </div>
  );
}