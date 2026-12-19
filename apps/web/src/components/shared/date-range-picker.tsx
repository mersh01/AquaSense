"use client";

import { cn } from "@/lib/utils";
import { Calendar } from "lucide-react";

export type DateRange = {
  from: string;
  to: string;
};

export type DateRangePickerProps = {
  value: DateRange;
  onChange: (next: DateRange) => void;
  presets?: boolean;
  className?: string;
};

function isoDateDaysAgo(days: number): string {
  const date = new Date();
  date.setDate(date.getDate() - days);
  return date.toISOString().slice(0, 10);
}

export function DateRangePicker({
  value,
  onChange,
  presets = true,
  className,
}: DateRangePickerProps) {
  return (
    <div className={cn("flex flex-wrap items-center gap-2", className)}>
      <div className="flex max-w-full flex-wrap items-center gap-1.5 rounded-md border border-slate-300 bg-white px-2.5 py-1.5 text-sm shadow-sm">
        <Calendar className="h-4 w-4 text-slate-400" />
        <input
          type="date"
          max={value.to || undefined}
          value={value.from}
          onChange={(e) => onChange({ ...value, from: e.target.value })}
          className="bg-transparent text-xs text-slate-800 focus:outline-none"
          aria-label="From date"
        />
        <span className="text-slate-400">→</span>
        <input
          type="date"
          min={value.from || undefined}
          value={value.to}
          onChange={(e) => onChange({ ...value, to: e.target.value })}
          className="bg-transparent text-xs text-slate-800 focus:outline-none"
          aria-label="To date"
        />
      </div>
      {presets ? (
        <div className="flex items-center gap-1 text-xs">
          {[
            { label: "7d", days: 7 },
            { label: "30d", days: 30 },
            { label: "90d", days: 90 },
          ].map((preset) => (
            <button
              key={preset.label}
              type="button"
              onClick={() =>
                onChange({
                  from: isoDateDaysAgo(preset.days),
                  to: isoDateDaysAgo(0),
                })
              }
              className="rounded border border-slate-200 bg-white px-2 py-1 text-slate-600 hover:bg-slate-50"
            >
              {preset.label}
            </button>
          ))}
        </div>
      ) : null}
    </div>
  );
}
