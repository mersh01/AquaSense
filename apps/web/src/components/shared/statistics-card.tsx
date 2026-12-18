"use client";

import { cn } from "@/lib/utils";
import type { ReactNode } from "react";

type CardTone = "default" | "sky" | "emerald" | "amber" | "rose";

const TONE_BORDER: Record<CardTone, string> = {
  default: "border-slate-200 bg-white",
  sky: "border-sky-200 bg-sky-50/40",
  emerald: "border-emerald-200 bg-emerald-50/40",
  amber: "border-amber-200 bg-amber-50/40",
  rose: "border-rose-200 bg-rose-50/40",
};

export type StatisticsCardProps = {
  label: string;
  value: string | number;
  subtitle?: string;
  icon?: ReactNode;
  tone?: CardTone;
  className?: string;
};

export function StatisticsCard({
  label,
  value,
  subtitle,
  icon,
  tone = "default",
  className,
}: StatisticsCardProps) {
  return (
    <div
      className={cn(
        "rounded-lg border p-4 shadow-sm transition-colors",
        TONE_BORDER[tone],
        className,
      )}
    >
      <div className="flex items-start justify-between gap-2">
        <p className="text-xs font-medium uppercase tracking-wide text-slate-500">{label}</p>
        {icon ? <span className="text-slate-400">{icon}</span> : null}
      </div>
      <p className="mt-2 text-2xl font-semibold tracking-tight text-slate-900">{value}</p>
      {subtitle ? <p className="mt-1 text-xs text-slate-500">{subtitle}</p> : null}
    </div>
  );
}
