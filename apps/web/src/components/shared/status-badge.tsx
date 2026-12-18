"use client";

import { cn } from "@/lib/utils";

type StatusTone = "emerald" | "amber" | "rose" | "sky" | "slate" | "indigo";

const STATUS_TONE_MAP: Record<string, StatusTone> = {
  ACTIVE: "emerald",
  APPROVED: "emerald",
  VALIDATED: "emerald",
  ACCEPTED: "emerald",
  COMPLETED: "emerald",
  RESOLVED: "emerald",
  VERIFIED: "emerald",
  PAID: "emerald",
  ONLINE: "emerald",
  MATCHED: "emerald",
  INSTALLED: "emerald",
  ISSUED: "sky",
  IN_PROGRESS: "sky",
  ASSIGNED: "sky",
  ACKNOWLEDGED: "sky",
  SCHEDULED: "sky",
  CORRECTED: "indigo",
  PARTIAL: "indigo",
  PARTIALLY_REFUNDED: "indigo",
  PENDING: "amber",
  OPEN: "amber",
  LOW: "amber",
  MEDIUM: "amber",
  IN_STOCK: "sky",
  DRAFT: "slate",
  INACTIVE: "slate",
  CLOSED: "slate",
  NEVER_SEEN: "slate",
  UNASSIGNED: "slate",
  SUSPENDED: "rose",
  CANCELLED: "rose",
  REJECTED: "rose",
  REVOKED: "rose",
  FAILED: "rose",
  OFFLINE: "rose",
  HIGH: "rose",
  CRITICAL: "rose",
  ESCALATED: "rose",
  REFUNDED: "rose",
  QUARANTINED: "rose",
  AMOUNT_MISMATCH: "rose",
  UNMATCHED_STATEMENT_LINE: "amber",
};

const TONE_CLASSES: Record<StatusTone, string> = {
  emerald: "border-emerald-200 bg-emerald-50 text-emerald-800",
  amber: "border-amber-200 bg-amber-50 text-amber-800",
  rose: "border-rose-200 bg-rose-50 text-rose-800",
  sky: "border-sky-200 bg-sky-50 text-sky-800",
  indigo: "border-indigo-200 bg-indigo-50 text-indigo-800",
  slate: "border-slate-200 bg-slate-100 text-slate-700",
};

export type StatusBadgeProps = {
  status: string | null | undefined;
  tone?: StatusTone;
  className?: string;
};

export function StatusBadge({ status, tone, className }: StatusBadgeProps) {
  if (!status) {
    return <span className="text-xs text-slate-400">—</span>;
  }
  const normalized = status.trim().toUpperCase();
  const resolvedTone = tone ?? STATUS_TONE_MAP[normalized] ?? "slate";
  return (
    <span
      className={cn(
        "inline-flex items-center rounded-full border px-2 py-0.5 text-xs font-medium tracking-tight",
        TONE_CLASSES[resolvedTone],
        className,
      )}
    >
      {status.replace(/_/g, " ")}
    </span>
  );
}
