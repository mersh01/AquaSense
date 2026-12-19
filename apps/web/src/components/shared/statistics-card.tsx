"use client";

import { cn } from "@/lib/utils";
import type { ReactNode } from "react";

type CardTone = "default" | "sky" | "emerald" | "amber" | "rose";

const ICON_TONES: Record<CardTone, string> = {
  default: "bg-indigo-50 text-indigo-700",
  sky: "bg-sky-50 text-sky-700",
  emerald: "bg-teal-50 text-teal-700",
  amber: "bg-amber-50 text-amber-700",
  rose: "bg-rose-50 text-rose-700",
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
        "panel h-full transition-colors",
        className,
      )}
    >
      <div className="flex flex-wrap-reverse items-center justify-between gap-1">
        <p className="text-sm font-medium text-slate-600">{label}</p>
        {icon ? <span className={cn("rounded-xl p-2", ICON_TONES[tone])}>{icon}</span> : null}
      </div>
      <p className="mt-2 break-words text-2xl font-semibold tracking-tight text-[var(--ink)] tabular-nums">{value}</p>
      {subtitle ? <p className="mt-1 text-xs text-slate-500">{subtitle}</p> : null}
    </div>
  );
}
