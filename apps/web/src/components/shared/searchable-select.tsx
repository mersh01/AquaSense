"use client";

import { cn } from "@/lib/utils";
import { Check, ChevronDown, Search, X } from "lucide-react";
import { useTranslations } from "next-intl";
import { useEffect, useId, useMemo, useRef, useState } from "react";

export type SelectOption = {
  value: string;
  label: string;
  description?: string;
  disabled?: boolean;
};

export type SearchableSelectProps = {
  id?: string;
  "aria-invalid"?: boolean;
  "aria-describedby"?: string;
  options: SelectOption[];
  value: string | null;
  onChange: (value: string | null) => void;
  placeholder?: string;
  searchPlaceholder?: string;
  allowClear?: boolean;
  disabled?: boolean;
  className?: string;
  onSearch?: (query: string) => void;
  loading?: boolean;
  error?: string | null;
  emptyMessage?: string;
  selectedOption?: SelectOption | null;
  debounceMs?: number;
};

export function SearchableSelect({
  options,
  value,
  onChange,
  placeholder,
  searchPlaceholder,
  allowClear = true,
  disabled = false,
  className,
  id,
  "aria-invalid": invalid,
  "aria-describedby": describedBy,
  onSearch,
  loading = false,
  error = null,
  emptyMessage,
  selectedOption = null,
  debounceMs = 300,
}: SearchableSelectProps) {
  const t = useTranslations();
  const resolvedPlaceholder = placeholder ?? t("common.selectOption");
  const resolvedSearch = searchPlaceholder ?? t("common.searchPlaceholder");
  const resolvedEmpty = emptyMessage ?? t("common.noMatches");
  const [open, setOpen] = useState(false);
  const [query, setQuery] = useState("");
  const containerRef = useRef<HTMLDivElement>(null);
  const trigger = useRef<HTMLButtonElement>(null);
  const remembered = useRef<SelectOption | null>(null);
  const onSearchRef = useRef(onSearch);
  const menuId = useId();
  onSearchRef.current = onSearch;

  function close() {
    setOpen(false);
    setQuery("");
    trigger.current?.focus();
  }

  useEffect(() => {
    if (!open) return;
    function handleOutsideClick(event: MouseEvent) {
      if (containerRef.current && !containerRef.current.contains(event.target as Node)) {
        setOpen(false);
        setQuery("");
      }
    }
    document.addEventListener("mousedown", handleOutsideClick);
    return () => document.removeEventListener("mousedown", handleOutsideClick);
  }, [open]);

  useEffect(() => {
    if (!onSearchRef.current) return;
    const handle = window.setTimeout(() => onSearchRef.current?.(query), query ? debounceMs : 0);
    return () => window.clearTimeout(handle);
  }, [query, debounceMs, open]);

  const selected = useMemo(() => {
    const fromOptions = options.find((opt) => opt.value === value) ?? null;
    if (fromOptions) {
      remembered.current = fromOptions;
      return fromOptions;
    }
    if (selectedOption && selectedOption.value === value) {
      remembered.current = selectedOption;
      return selectedOption;
    }
    if (value && remembered.current?.value === value) return remembered.current;
    if (value) return { value, label: value };
    return null;
  }, [options, selectedOption, value]);

  const filtered = useMemo(() => {
    if (onSearch) return options;
    const q = query.trim().toLowerCase();
    if (!q) return options;
    return options.filter(
      (opt) =>
        opt.label.toLowerCase().includes(q) ||
        (opt.description?.toLowerCase().includes(q) ?? false) ||
        opt.value.toLowerCase().includes(q),
    );
  }, [onSearch, options, query]);

  const canClear = allowClear && selected && !disabled;
  return (
    <div ref={containerRef} className={cn("relative", className)}
      onBlur={(event) => {
        if (!event.currentTarget.contains(event.relatedTarget)) {
          setOpen(false);
          setQuery("");
        }
      }}
      onKeyDown={(event) => {
        if (event.key === "Escape" && open) {
          event.preventDefault();
          event.stopPropagation();
          close();
        }
      }}>
      <button
        id={id}
        ref={trigger}
        data-invalid={invalid}
        aria-describedby={describedBy}
        aria-expanded={open}
        aria-controls={open ? menuId : undefined}
        type="button"
        disabled={disabled}
        onClick={() => open ? close() : setOpen(true)}
        className="flex w-full items-center justify-between gap-2 rounded-md border border-slate-300 bg-white px-3 py-2 text-left text-sm shadow-sm focus:border-sky-500 focus:outline-none focus:ring-1 focus:ring-sky-500 disabled:bg-slate-100 data-[invalid=true]:border-rose-600"
      >
        <span className={cn("truncate", canClear && "pr-6", selected ? "text-slate-900" : "text-slate-400")}>
          {selected ? selected.label : resolvedPlaceholder}
        </span>
        <ChevronDown className="h-4 w-4 shrink-0 text-slate-400" />
      </button>
      {canClear && (
        <button type="button" aria-label={t("common.clear", { label: selected.label })}
          className="absolute right-7 top-1 rounded p-2 text-slate-500 hover:bg-slate-100"
          onClick={() => { remembered.current = null; onChange(null); close(); }}>
          <X size={14} />
        </button>
      )}

      {open ? (
        <div id={menuId} className="absolute z-40 mt-1 w-full rounded-md border border-slate-200 bg-white shadow-lg">
          <div className="flex items-center gap-2 border-b border-slate-100 px-2.5 py-2">
            <Search className="h-3.5 w-3.5 text-slate-400" />
            <input
              type="text"
              aria-label={resolvedSearch}
              autoFocus
              onKeyDown={(event) => {
                if (event.key === "Enter" || event.key === "ArrowDown") {
                  event.preventDefault();
                  const first = containerRef.current?.querySelector<HTMLButtonElement>("li button:enabled");
                  if (event.key === "Enter") first?.click();
                  else first?.focus();
                }
              }}
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder={resolvedSearch}
              className="w-full bg-transparent text-sm text-slate-900 placeholder:text-slate-400 focus:outline-none"
            />
          </div>
          <ul className="max-h-56 overflow-y-auto py-1 text-sm">
            {error ? (
              <li className="px-3 py-2 text-xs text-rose-700" role="alert">{error}</li>
            ) : loading ? (
              <li className="px-3 py-2 text-xs text-slate-500">{t("common.loadingEllipsis")}</li>
            ) : filtered.length === 0 ? (
              <li className="px-3 py-2 text-xs text-slate-500">{resolvedEmpty}</li>
            ) : (
              filtered.map((opt) => (
                <li key={opt.value}>
                  <button
                    type="button"
                    disabled={opt.disabled}
                    onClick={() => {
                      remembered.current = opt;
                      onChange(opt.value);
                      close();
                    }}
                    className={cn(
                      "flex w-full items-center justify-between gap-2 px-3 py-2 text-left hover:bg-sky-50 disabled:opacity-40",
                      opt.value === value && "bg-sky-50/80 font-medium text-sky-900",
                    )}
                  >
                    <span className="min-w-0">
                      <span className="block truncate">{opt.label}</span>
                      {opt.description ? (
                        <span className="block truncate text-xs text-slate-500">
                          {opt.description}
                        </span>
                      ) : null}
                    </span>
                    {opt.value === value ? <Check className="h-4 w-4 shrink-0 text-sky-700" /> : null}
                  </button>
                </li>
              ))
            )}
          </ul>
        </div>
      ) : null}
    </div>
  );
}
