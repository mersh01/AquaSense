"use client";

import { ApiError, SESSION_REJECTED_EVENT } from "@/lib/api/http";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { SessionProvider, useSession } from "next-auth/react";
import { createContext, useContext, useEffect, useState, type ReactNode } from "react";

const OidcContext = createContext(false);
export const useOidcEnabled = () => useContext(OidcContext);
const SessionExpired = createContext(false);
export const useSessionExpired = () => useContext(SessionExpired);

export function AquaSenseSessionProvider({ children, oidcEnabled }: { children: ReactNode; oidcEnabled: boolean }) {
  return (
    <OidcContext.Provider value={oidcEnabled}>
      <SessionProvider>
        <SessionQueries>{children}</SessionQueries>
      </SessionProvider>
    </OidcContext.Provider>
  );
}

function SessionQueries({ children }: { children: ReactNode }) {
  const { data, status } = useSession();
  const oidc = useOidcEnabled();
  const identity = oidc ? `${status}:${data?.subject ?? ""}` : "local";
  const expires = data?.accessExpiresAt;
  const [rejected, setRejected] = useState<string>();
  const sessionKey = `${identity}:${expires}`;

  useEffect(() => {
    if (!oidc || !expires) return;
    const expire = () => setRejected(sessionKey);
    const timer = window.setTimeout(expire, Math.max(0, expires - Date.now()));
    window.addEventListener(SESSION_REJECTED_EVENT, expire);
    return () => {
      window.clearTimeout(timer);
      window.removeEventListener(SESSION_REJECTED_EVENT, expire);
    };
  }, [oidc, sessionKey, expires]);

  const expired = rejected === sessionKey;
  return (
    <SessionExpired.Provider value={expired}>
      <QueryScope key={expired ? "expired" : identity}>{children}</QueryScope>
    </SessionExpired.Provider>
  );
}

function QueryScope({ children }: { children: ReactNode }) {
  const [queryClient] = useState(
    () =>
      new QueryClient({
        defaultOptions: {
          queries: {
            staleTime: 15_000,
            retry: (count, error) => count < 1 && !(error instanceof ApiError && error.status < 500),
            refetchOnWindowFocus: false,
          },
        },
      }),
  );

  return <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>;
}
