import { readdirSync, readFileSync, statSync } from "node:fs";
import path from "node:path";
import { describe, expect, it } from "vitest";
import { englishKeys, flattenMessages, englishMessages } from "./messages";

const SRC = path.resolve(__dirname, "..");
const KEY_PATTERN = /^[a-z][a-zA-Z0-9]*(\.[a-zA-Z0-9]+)+$/;
const CALL_PATTERN = /\bt\(\s*["']([a-z][a-zA-Z0-9]*(?:\.[a-zA-Z0-9]+)+)["']/g;
const LABEL_KEY_PATTERN = /labelKey:\s*["']([a-z][a-zA-Z0-9]*(?:\.[a-zA-Z0-9]+)+)["']/g;

function walk(directory: string): string[] {
  return readdirSync(directory).flatMap((entry) => {
    const full = path.join(directory, entry);
    if (statSync(full).isDirectory()) return walk(full);
    return /\.(ts|tsx)$/.test(entry) && !entry.endsWith(".test.ts") && !entry.endsWith(".test.tsx")
      ? [full]
      : [];
  });
}

describe("English translation catalog", () => {
  it("contains every key referenced by the web app", () => {
    const catalog = new Set(englishKeys());
    const missing = new Set<string>();
    for (const file of walk(SRC)) {
      const source = readFileSync(file, "utf8");
      for (const pattern of [CALL_PATTERN, LABEL_KEY_PATTERN]) {
        pattern.lastIndex = 0;
        for (const match of source.matchAll(pattern)) {
          if (!catalog.has(match[1])) missing.add(`${match[1]} (${path.relative(SRC, file)})`);
        }
      }
    }
    expect([...missing].sort()).toEqual([]);
  });

  it("uses stable dotted keys and non-empty English values", () => {
    const flat = flattenMessages(englishMessages());
    expect(Object.keys(flat).length).toBeGreaterThan(50);
    for (const [key, value] of Object.entries(flat)) {
      expect(key).toMatch(KEY_PATTERN);
      expect(value.trim().length).toBeGreaterThan(0);
      expect(value).not.toMatch(/[<>]/);
    }
  });
});
