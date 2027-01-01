"use client";

import {
  DEFAULT_LOCALE,
  LANGUAGE_COOKIE,
  englishMessages,
  flattenMessages,
  mergeCatalog,
  normalizeLocale,
  type MessageTree,
} from "@/i18n/messages";
import { fetchCurrentUserProfile, savePreferredLanguage } from "@/lib/api/profile";
import {
  fetchPublicTranslations,
  fetchTenantTranslations,
  listPublicLanguages,
  listTenantLanguages,
  type LanguageOption,
} from "@/lib/api/translations";
import { useActiveTenantId } from "@/lib/hooks/use-tenant";
import { NextIntlClientProvider } from "next-intl";
import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from "react";

type I18nContextValue = {
  locale: string;
  languages: LanguageOption[];
  setLocale: (locale: string) => Promise<void>;
};

const I18nContext = createContext<I18nContextValue>({
  locale: DEFAULT_LOCALE,
  languages: [{ code: "en", name: "English" }],
  setLocale: async () => undefined,
});

export function useI18n() {
  return useContext(I18nContext);
}

function readCookieLocale() {
  if (typeof document === "undefined") return DEFAULT_LOCALE;
  const match = document.cookie.split("; ").find((entry) => entry.startsWith(`${LANGUAGE_COOKIE}=`));
  return normalizeLocale(match?.split("=")[1]) ?? DEFAULT_LOCALE;
}

function writeCookieLocale(locale: string) {
  document.cookie = `${LANGUAGE_COOKIE}=${locale}; path=/; max-age=31536000; samesite=lax`;
  document.documentElement.lang = locale;
}

export function I18nProvider({
  children,
  initialLocale = DEFAULT_LOCALE,
  initialMessages,
}: {
  children: ReactNode;
  initialLocale?: string;
  initialMessages?: MessageTree;
}) {
  const tenantId = useActiveTenantId();
  const [locale, setLocaleState] = useState(normalizeLocale(initialLocale) ?? DEFAULT_LOCALE);
  const [messages, setMessages] = useState<MessageTree>(initialMessages ?? englishMessages());
  const [languages, setLanguages] = useState<LanguageOption[]>([{ code: "en", name: "English" }]);

  const applyCatalog = useCallback(async (nextLocale: string, activeTenant: string | null) => {
    try {
      const catalog = activeTenant
        ? await fetchTenantTranslations(activeTenant, nextLocale)
        : await fetchPublicTranslations(nextLocale);
      setMessages(mergeCatalog(englishMessages(), catalog.translations));
    } catch {
      setMessages(englishMessages());
    }
  }, []);

  useEffect(() => {
    if (process.env.VITEST) return;
    const cookieLocale = readCookieLocale();
    setLocaleState(cookieLocale);
    document.documentElement.lang = cookieLocale;
    void (async () => {
      try {
        const profile = await fetchCurrentUserProfile();
        const preferred = normalizeLocale(profile.preferredLanguage);
        if (preferred) {
          setLocaleState(preferred);
          writeCookieLocale(preferred);
        }
      } catch {
        // Signed-out pages keep the cookie or English catalog.
      }
      try {
        const available = tenantId
          ? (await listTenantLanguages(tenantId)).filter((language) => language.enabled !== false)
          : await listPublicLanguages();
        if (available.length) setLanguages(available);
      } catch {
        // Keep the English fallback list.
      }
    })();
  }, [tenantId]);

  useEffect(() => {
    if (process.env.VITEST) return;
    void applyCatalog(locale, tenantId);
  }, [applyCatalog, locale, tenantId]);

  const setLocale = useCallback(async (next: string) => {
    const normalized = normalizeLocale(next) ?? DEFAULT_LOCALE;
    setLocaleState(normalized);
    writeCookieLocale(normalized);
    try {
      await savePreferredLanguage(normalized);
    } catch {
      // Public pages and signed-out users keep the cookie only.
    }
  }, []);

  const value = useMemo(() => ({ locale, languages, setLocale }), [locale, languages, setLocale]);

  return (
    <I18nContext.Provider value={value}>
      <NextIntlClientProvider
        locale={locale}
        messages={messages}
        timeZone="UTC"
        getMessageFallback={({ key }) => flattenMessages(englishMessages())[key] ?? key}
      >
        {children}
      </NextIntlClientProvider>
    </I18nContext.Provider>
  );
}
