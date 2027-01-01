"use client";

import { useTranslations } from "next-intl";

export function Brand() {
  const t = useTranslations();
  return (
    <span className="inline-flex items-center gap-2 text-[21px] font-bold tracking-tight text-[var(--ink)]">
      <svg viewBox="0 0 36 40" className="h-9 w-8" aria-hidden="true">
        <path fill="#007aa9" d="M18 0C14 7 2 17 2 25a16 15 0 0 0 32 0C34 17 22 7 18 0Z" />
        <path fill="#16cecb" d="M2 25q6-9 16-3t16 0q2 14-14 16Q6 38 2 25Z" />
        <path fill="#06476e" d="M3 30q6-8 16-3t15-3a16 16 0 0 1-31 6Z" />
        <path d="M2 26q6-8 16-3t16-1" stroke="white" strokeWidth="2.6" fill="none" />
      </svg>
      {t("public.app.name")}
    </span>
  );
}
