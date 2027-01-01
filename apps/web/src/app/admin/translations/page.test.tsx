import { setDevTenantId } from "@/lib/dev/tenant-session";
import { Permission } from "@/lib/permissions";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, expect, it, vi } from "vitest";
import TranslationsAdminPage from "./page";

function setup(permissionCodes: string[]) {
  setDevTenantId("water");
  const save = vi.fn();
  const fetch = vi.fn(async (url: string, init: RequestInit) => {
    const tenantId = new Headers(init.headers).get("x-tenant-id");
    if (url.endsWith("/permissions")) return Response.json({ tenantId, permissionCodes });
    if (url.includes("/translations/admin/languages") && (!init.method || init.method === "GET")) {
      return Response.json([
        {
          code: "en",
          name: "English",
          enabled: true,
          defaultLanguage: true,
          completionPercent: 100,
          translatedKeys: 2,
          publishedKeys: 2,
          totalKeys: 2,
        },
        {
          code: "am",
          name: "Amharic",
          enabled: true,
          defaultLanguage: false,
          completionPercent: 50,
          translatedKeys: 1,
          publishedKeys: 1,
          totalKeys: 2,
        },
      ]);
    }
    if (url.includes("/translations/admin/available-languages")) {
      return Response.json([]);
    }
    if (url.includes("/translations/admin/entries") && init.method === "PUT") {
      save(JSON.parse(String(init.body)));
      return Response.json({
        key: "common.save",
        english: "Save",
        platformValue: null,
        tenantValue: "አስቀምጥ",
        status: "DRAFT",
        placeholders: [],
      });
    }
    if (url.includes("/translations/admin/entries")) {
      return Response.json({
        content: [
          {
            key: "common.save",
            english: "Save",
            platformValue: null,
            tenantValue: null,
            status: null,
            placeholders: [],
          },
          {
            key: "public.signIn.welcome",
            english: "Welcome, {name}",
            platformValue: null,
            tenantValue: "<script>alert(1)</script>",
            status: "DRAFT",
            placeholders: ["name"],
          },
        ],
        page: 0,
        size: 20,
        totalElements: 2,
      });
    }
    return Response.json({});
  });
  vi.stubGlobal("fetch", fetch);
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <TranslationsAdminPage />
    </QueryClientProvider>,
  );
  return { save, user: userEvent.setup() };
}

afterEach(() => vi.unstubAllGlobals());

it("hides the translation admin without manage permission", async () => {
  setup([Permission.tenantSettingsRead]);
  expect(await screen.findByText("Access unavailable")).toBeInTheDocument();
});

it("shows completion, searches, and renders translations as plain text", async () => {
  const { user, save } = setup([Permission.translationManage]);
  expect(await screen.findByText("100%")).toBeInTheDocument();
  expect(await screen.findByText("Save")).toBeInTheDocument();
  expect(screen.getByText("<script>alert(1)</script>")).toBeInTheDocument();
  expect(document.querySelector("script")).toBeNull();
  await user.click(screen.getByText("common.save"));
  const field = await screen.findByLabelText("Translation");
  await user.clear(field);
  await user.type(field, "አስቀምጥ");
  await user.click(screen.getByRole("button", { name: "Save draft" }));
  expect(save).toHaveBeenCalledWith({ language: "en", key: "common.save", value: "አስቀምጥ" });
});
