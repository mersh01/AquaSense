import { readFileSync, writeFileSync, mkdirSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const root = join(dirname(fileURLToPath(import.meta.url)), "..");
const srs = readFileSync(join(root, "srs.md"), "utf8");
const re =
  /\*\*(FR-[A-Z]+-\d+|NFR-\d+)\s*(?:\[([MFC])\])?\*\*\s*[—-]\s*(.+)/g;

const phaseByPrefix = {
  TEN: 2,
  ORG: 2,
  IAM: 3,
  CUS: 4,
  DEV: 5,
  IOT: 6,
  MET: 7,
  DST: 11,
  NRW: 11,
  BIL: 8,
  PAY: 9,
  INV: 10,
  MNT: 10,
  SUP: 12,
  GIS: 11,
  ALT: 7,
  REP: 7,
  POR: 8,
  MOB: 12,
  AUD: 1,
};

const rows = [];
let m;
while ((m = re.exec(srs)) !== null) {
  const id = m[1];
  const priority = m[2] ?? "—";
  const description = m[3].trim();
  const tag = id.startsWith("NFR") ? "NFR" : id.split("-")[1];
  const phase = id.startsWith("NFR")
    ? "Cross-cutting"
    : String(phaseByPrefix[tag] ?? "TBD");
  rows.push(
    `| ${id} | ${description.replace(/\|/g, "\\|")} | ${priority} | ${tag} | ${phase} | NOT_STARTED | — |`,
  );
}

const header = `# AquaSense Requirements Traceability Matrix

**Last updated:** 2026-12-15  
**Source of truth:** \`srs.md\` v1.0 (draft)  
**Generator:** \`scripts/generate-rtm.mjs\`

Statuses: \`NOT_STARTED\` | \`PLANNED\` | \`IN_PROGRESS\` | \`IMPLEMENTED\` | \`VERIFIED\` | \`BLOCKED\` | \`DEFERRED\`

External interfaces (IF-01–IF-11), business rules (BR-01–BR-15), and use cases (UC-01–UC-10) remain documented in \`srs.md\` sections 4–7; extend this matrix when those identifiers are mapped to modules.

| Requirement ID | Description | Priority (M/F/C) | Module tag | Implementation phase | Status | Evidence |
|---|---|---:|---|---|---|---|
`;

const outPath = join(root, "docs", "implementation", "REQUIREMENTS_TRACEABILITY.md");
mkdirSync(dirname(outPath), { recursive: true });
writeFileSync(outPath, header + rows.join("\n") + "\n");
console.log(`Wrote ${rows.length} requirement rows to ${outPath}`);