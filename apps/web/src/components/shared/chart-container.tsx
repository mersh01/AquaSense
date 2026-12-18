"use client";

import { cn, formatNumber } from "@/lib/utils";
import type { ReactNode } from "react";

export type ChartSeriesPoint = {
  label: string;
  value: number;
  hint?: string;
  colorClass?: string;
};

export type ChartContainerProps = {
  title: string;
  subtitle?: string;
  data?: ChartSeriesPoint[];
  unit?: string;
  actions?: ReactNode;
  children?: ReactNode;
  emptyMessage?: string;
  className?: string;
};

export function ChartContainer({
  title,
  subtitle,
  data,
  unit = "",
  actions,
  children,
  emptyMessage = "No chart data available.",
  className,
}: ChartContainerProps) {
  const maxVal = data && data.length > 0 ? Math.max(...data.map((d) => d.value), 1) : 1;

  return (
    <section
      className={cn("rounded-lg border border-slate-200 bg-white p-4 shadow-sm", className)}
    >
      <header className="flex flex-wrap items-start justify-between gap-2">
        <div>
          <h3 className="text-sm font-semibold text-slate-900">{title}</h3>
          {subtitle ? <p className="text-xs text-slate-500">{subtitle}</p> : null}
        </div>
        {actions ? <div>{actions}</div> : null}
      </header>

      <div className="mt-4">
        {children ? (
          children
        ) : !data || data.length === 0 ? (
          <p className="py-6 text-center text-xs text-slate-500">{emptyMessage}</p>
        ) : (
          <div className="space-y-2.5">
            {data.map((point) => {
              const pct = Math.max(0, Math.min(100, (point.value / maxVal) * 100));
              return (
                <div key={point.label} className="space-y-1">
                  <div className="flex items-center justify-between text-xs">
                    <span className="truncate font-medium text-slate-700">{point.label}</span>
                    <span className="font-mono text-slate-600">
                      {formatNumber(point.value)}
                      {unit ? ` ${unit}` : ""}
                      {point.hint ? ` · ${point.hint}` : ""}
                    </span>
                  </div>
                  <div className="h-2 w-full overflow-hidden rounded-full bg-slate-100">
                    <div
                      className={cn(
                        "h-full rounded-full transition-all",
                        point.colorClass ?? "bg-sky-600",
                      )}
                      style={{ width: `${pct}%` }}
                    />
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </div>
    </section>
  );
}
