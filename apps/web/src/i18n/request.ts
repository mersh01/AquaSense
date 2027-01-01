import { cookies } from "next/headers";
import { getRequestConfig } from "next-intl/server";
import { DEFAULT_LOCALE, LANGUAGE_COOKIE, loadMessages, normalizeLocale } from "./messages";

export default getRequestConfig(async () => {
  const store = await cookies();
  const locale = normalizeLocale(store.get(LANGUAGE_COOKIE)?.value) ?? DEFAULT_LOCALE;
  return {
    locale,
    messages: await loadMessages(locale),
  };
});
