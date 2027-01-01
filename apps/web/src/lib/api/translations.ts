import { apiRequest, tenantRequest } from "./http";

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
