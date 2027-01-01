import { apiRequest, tenantFetch, tenantRequest } from "@/lib/api/http";

export type LanguageOption = {
  code: string;
  name: string;
  enabled?: boolean;
  defaultLanguage?: boolean;
};

export type PublishedCatalog = {
  language: string;
  version: string;
  translations: Record<string, string>;
};

export type AdminLanguage = {
  code: string;
  name: string;
  enabled: boolean;
  defaultLanguage: boolean;
  completionPercent: number;
  translatedKeys: number;
  publishedKeys: number;
  totalKeys: number;
};

export type AvailableLanguage = { code: string; name: string };

export type TranslationEntry = {
  key: string;
  english: string;
  platformValue: string | null;
  tenantValue: string | null;
  status: string | null;
  placeholders: string[];
};

export type TranslationEntryPage = {
  content: TranslationEntry[];
  page: number;
  size: number;
  totalElements: number;
};

export function listPublicLanguages() {
  return apiRequest<LanguageOption[]>("public/languages");
}

export function fetchPublicTranslations(language: string) {
  return apiRequest<PublishedCatalog>(`public/translations?language=${encodeURIComponent(language)}`);
}

export function listTenantLanguages(tenantId: string) {
  return tenantRequest<LanguageOption[]>(tenantId, "translations/languages");
}

export function fetchTenantTranslations(tenantId: string, language: string) {
  return tenantRequest<PublishedCatalog>(
    tenantId,
    `translations?language=${encodeURIComponent(language)}`,
  );
}

export function listAdminLanguages(tenantId: string) {
  return tenantRequest<AdminLanguage[]>(tenantId, "translations/admin/languages");
}

export function listAvailableLanguages(tenantId: string) {
  return tenantRequest<AvailableLanguage[]>(tenantId, "translations/admin/available-languages");
}

export function addLanguage(tenantId: string, code: string, name?: string) {
  return tenantRequest<AdminLanguage>(tenantId, "translations/admin/languages", {
    method: "POST",
    body: JSON.stringify({ code, name }),
  });
}

export function setLanguageEnabled(tenantId: string, code: string, enabled: boolean) {
  return tenantRequest<AdminLanguage>(tenantId, `translations/admin/languages/${code}`, {
    method: "PATCH",
    body: JSON.stringify({ enabled }),
  });
}

export function listTranslationEntries(
  tenantId: string,
  language: string,
  q: string,
  page: number,
  size = 20,
) {
  const params = new URLSearchParams({ language, page: String(page), size: String(size) });
  if (q.trim()) params.set("q", q.trim());
  return tenantRequest<TranslationEntryPage>(tenantId, `translations/admin/entries?${params}`);
}

export function saveTranslationDraft(tenantId: string, language: string, key: string, value: string) {
  return tenantRequest<TranslationEntry>(tenantId, "translations/admin/entries", {
    method: "PUT",
    body: JSON.stringify({ language, key, value }),
  });
}

export function publishTranslations(tenantId: string, language: string) {
  return tenantRequest<{ language: string; publishedCount: number }>(tenantId, "translations/admin/publish", {
    method: "POST",
    body: JSON.stringify({ language }),
  });
}

export async function exportTranslations(tenantId: string, language: string, format: "csv" | "json") {
  const response = await tenantFetch(
    tenantId,
    `translations/admin/export?language=${encodeURIComponent(language)}&format=${format}`,
  );
  if (!response.ok) {
    throw new Error(`Failed to export translations (${response.status})`);
  }
  return response.text();
}

export async function importTranslations(tenantId: string, language: string, file: File) {
  const body = new FormData();
  body.set("file", file);
  const format = file.name.toLowerCase().endsWith(".csv") ? "csv" : "json";
  const response = await tenantFetch(
    tenantId,
    `translations/admin/import?language=${encodeURIComponent(language)}&format=${format}`,
    { method: "POST", body },
  );
  if (!response.ok) {
    const detail = await response.text();
    throw new Error(detail || `Failed to import translations (${response.status})`);
  }
  return response.json() as Promise<{ importedCount: number }>;
}
