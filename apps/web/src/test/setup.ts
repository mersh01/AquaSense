import "@testing-library/jest-dom/vitest";
import { cleanup } from "@testing-library/react";
import { afterEach, vi } from "vitest";

vi.mock("next-intl", async () => {
  const { englishMessages, flattenMessages } = await import("@/i18n/messages");
  const english = flattenMessages(englishMessages());
  function translate(key: string, values?: Record<string, string | number>) {
    let text = english[key] ?? key;
    if (values) {
      for (const [name, value] of Object.entries(values)) {
        text = text.replaceAll(`{${name}}`, String(value));
      }
    }
    return text;
  }
  return {
    useTranslations: () => Object.assign(translate, { rich: translate, markup: translate }),
    useLocale: () => "en",
    NextIntlClientProvider: ({ children }: { children: unknown }) => children,
    useFormatter: () => ({
      dateTime: (value: Date) => value.toLocaleString("en"),
      number: (value: number) => new Intl.NumberFormat("en").format(value),
    }),
  };
});

// jsdom does not implement the native dialog open/close methods.
HTMLDialogElement.prototype.showModal ??= function () {
  this.open = true;
};
HTMLDialogElement.prototype.close ??= function () {
  this.open = false;
  this.dispatchEvent(new Event("close"));
};

// React 19 testing environment flag (see https://react.dev/reference/react/act)
(globalThis as typeof globalThis & { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT =
  true;

afterEach(() => {
  cleanup();
  window.sessionStorage.clear();
});
