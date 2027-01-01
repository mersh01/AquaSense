import english from "../../messages/en.json";

export const DEFAULT_LOCALE = "en";
export const LANGUAGE_COOKIE = "aquasense.language";

export type MessageTree = { [key: string]: string | MessageTree };

export function normalizeLocale(value: string | null | undefined): string | null {
  if (!value) return null;
  const normalized = value.trim().toLowerCase();
  if (!normalized) return null;
  return normalized.length > 2 && normalized[2] === "-" ? normalized.slice(0, 2) : normalized;
}

export function nestMessages(flat: Record<string, string>): MessageTree {
  const root: MessageTree = {};
  for (const [key, value] of Object.entries(flat)) {
    const parts = key.split(".");
    let cursor: MessageTree = root;
    for (let index = 0; index < parts.length - 1; index += 1) {
      const part = parts[index];
      const next = cursor[part];
      if (!next || typeof next === "string") {
        cursor[part] = {};
      }
      cursor = cursor[part] as MessageTree;
    }
    cursor[parts[parts.length - 1]] = value;
  }
  return root;
}

export function flattenMessages(tree: MessageTree, prefix = ""): Record<string, string> {
  const flat: Record<string, string> = {};
  for (const [key, value] of Object.entries(tree)) {
    const path = prefix ? `${prefix}.${key}` : key;
    if (typeof value === "string") {
      flat[path] = value;
    } else {
      Object.assign(flat, flattenMessages(value, path));
    }
  }
  return flat;
}

function placeholders(value: string): string {
  return [...value.matchAll(/\{([a-zA-Z0-9_]+)\}/g)]
    .map((match) => match[1])
    .sort()
    .join(",");
}

export function mergeCatalog(base: MessageTree, overlay: Record<string, string>): MessageTree {
  const flat = flattenMessages(base);
  for (const [key, value] of Object.entries(overlay)) {
    const english = flat[key];
    if (english === undefined || !value.trim()) continue;
    if (placeholders(english) !== placeholders(value)) continue;
    flat[key] = value;
  }
  return nestMessages(flat);
}

export async function loadMessages(locale: string): Promise<MessageTree> {
  if (locale === DEFAULT_LOCALE) {
    return english as MessageTree;
  }
  try {
    const localized = (await import(`../../messages/${locale}.json`)).default as MessageTree;
    return mergeCatalog(english as MessageTree, flattenMessages(localized));
  } catch {
    return english as MessageTree;
  }
}

export function englishMessages(): MessageTree {
  return english as MessageTree;
}

export function englishKeys(): string[] {
  return Object.keys(flattenMessages(english as MessageTree)).sort();
}
