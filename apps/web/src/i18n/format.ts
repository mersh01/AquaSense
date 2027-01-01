"use client";

import { useLocale } from "next-intl";

export function useLocaleFormatters() {
  const locale = useLocale();
  return {
    locale,
    formatDateTime(value: string | null | undefined) {
      if (!value) return "—";
      const date = new Date(value);
      if (Number.isNaN(date.getTime())) return value;
      return date.toLocaleString(locale);
    },
    formatDate(value: string | null | undefined) {
      if (!value) return "—";
      const date = new Date(value);
      if (Number.isNaN(date.getTime())) return value;
      return date.toLocaleDateString(locale);
    },
    formatNumber(value: number | null | undefined, maximumFractionDigits = 2) {
      if (value === null || value === undefined || Number.isNaN(value)) return "—";
      return new Intl.NumberFormat(locale, { maximumFractionDigits }).format(value);
    },
  };
}
