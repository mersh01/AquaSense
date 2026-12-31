"use client";

import { LogOut } from "lucide-react";
import { useSessionExpired } from "@/components/providers/session-provider";
import { useSession } from "next-auth/react";
import { useState } from "react";
import { signOutAction } from "./auth-actions";

export function AuthNav({ oidcEnabled = false }: { oidcEnabled?: boolean }) {
  const { data: session } = useSession();
  const sessionExpired = useSessionExpired();
  const [pending, setPending] = useState(false);
  const [failed, setFailed] = useState(false);

  if (!oidcEnabled) {
    return (
      <span className="rounded bg-slate-100 px-2 py-0.5 text-xs text-slate-600">
        Dev mode
      </span>
    );
  }

  if (!session?.user || !session.subject || sessionExpired) return null;

  const label = session.user.email ?? session.user.name ?? "Account";

  async function endSession() {
    setFailed(false);
    setPending(true);
    try {
      await signOutAction(session?.logoutUrl);
    } catch {
      setFailed(true);
      setPending(false);
    }
  }

  return (
    <div className="relative flex items-center gap-2">
      <span title={label} className="hidden max-w-36 truncate text-sm text-slate-600 xl:block">{label}</span>
      <button
        type="button"
        onClick={() => void endSession()}
        disabled={pending}
        title={`Sign out · ${label}`}
        className="flex items-center gap-2 rounded-lg p-2 text-sm text-slate-600 hover:bg-slate-100"
      >
        <LogOut size={17} />
        <span className="sr-only 2xl:not-sr-only">{pending ? "Signing out…" : "Sign out"}</span>
      </button>
      {failed && <p role="alert" className="absolute right-0 top-full w-56 rounded-lg bg-rose-50 p-3 text-sm text-rose-900">Could not sign out. Please try again.</p>}
    </div>
  );
}