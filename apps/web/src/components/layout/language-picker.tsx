"use client";

import { useI18n } from "@/components/providers/i18n-provider";
import { useTranslations } from "next-intl";

export function LanguagePicker({ compact = false }: { compact?: boolean }) {
  const t = useTranslations();
  const { locale, languages, setLocale } = useI18n();
  const options = languages.some((language) => language.code === locale)
    ? languages
    : [...languages, { code: locale, name: locale }];
  return (
    <label className={compact ? "text-xs text-slate-600" : "text-sm text-slate-600"}>
      <span className="sr-only">{t("common.language")}</span>
      <select
        aria-label={t("common.language")}
        className="rounded-lg border border-slate-200 bg-white px-2 py-2 text-sm text-slate-800"
        value={locale}
        onChange={(event) => void setLocale(event.target.value)}
      >
        {options.map((language) => (
          <option key={language.code} value={language.code}>
            {language.name}
          </option>
        ))}
      </select>
    </label>
  );
}
