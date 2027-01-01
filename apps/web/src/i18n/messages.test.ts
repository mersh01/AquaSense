import { describe, expect, it } from "vitest";
import { englishMessages, flattenMessages, mergeCatalog } from "./messages";

describe("mergeCatalog", () => {
  it("keeps English when a published value changes placeholders", () => {
    const merged = flattenMessages(
      mergeCatalog(englishMessages(), {
        "public.signIn.welcome": "Welcome, {name}",
        "public.signIn.submit": "ግባ",
      }),
    );
    expect(merged["public.signIn.welcome"]).toBe("Welcome to");
    expect(merged["public.signIn.submit"]).toBe("ግባ");
  });
});
