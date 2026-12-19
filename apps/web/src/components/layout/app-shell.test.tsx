import { AquaSenseSessionProvider } from "@/components/providers/session-provider";
import { setDevTenantId } from "@/lib/dev/tenant-session";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { type ReactNode } from "react";
import { afterEach, expect, it, vi } from "vitest";
import { AppShell } from "./app-shell";

vi.mock("next/navigation", () => ({
  usePathname: () => "/",
  useSearchParams: () => new URLSearchParams(),
}));

const expires = Date.now() + 60000;
vi.mock("next-auth/react", () => ({
  SessionProvider: ({ children }: { children: ReactNode }) => children,
  useSession: () => ({
    status: "authenticated",
    data: { subject: "operator", user: { name: "Operator" }, accessExpiresAt: expires },
  }),
}));

function mount() {
  render(
    <AquaSenseSessionProvider oidcEnabled>
      <AppShell><p>Workspace content</p></AppShell>
    </AquaSenseSessionProvider>,
  );
}

afterEach(() => vi.unstubAllGlobals());

it("does not restart the membership query when the picker mounts after an error", async () => {
  const fetcher = vi.fn()
    .mockResolvedValueOnce(Response.json({}, { status: 503 }))
    .mockResolvedValueOnce(Response.json([]));
  vi.stubGlobal("fetch", fetcher);
  mount();
  const retry = await screen.findByRole("button", { name: "Retry loading tenants" });
  expect(fetcher).toHaveBeenCalledTimes(1);
  await userEvent.click(retry);
  expect(await screen.findByText("No active memberships")).toBeInTheDocument();
  expect(fetcher).toHaveBeenCalledTimes(2);
});

it("stops workspace requests and offers sign-in when the API rejects the session", async () => {
  setDevTenantId("old-utility");
  const fetcher = vi.fn(async () => Response.json({}, { status: 401 }));
  vi.stubGlobal("fetch", fetcher);
  mount();
  await waitFor(() => expect(screen.getByRole("button", { name: "Sign in" })).toBeInTheDocument());
  expect(screen.queryByText("Workspace content")).toBeNull();
  expect(fetcher).toHaveBeenCalledTimes(1);
});
