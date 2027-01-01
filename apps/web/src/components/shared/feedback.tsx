"use client";

import { cn } from "@/lib/utils";
import { AlertCircle, Building2, CheckCircle2, Info, Loader2 } from "lucide-react";
import { useTranslations } from "next-intl";
import type { ReactNode } from "react";

export function ErrorAlert({
  message,
  onRetry,
  className,
}: {
  message: string | null | undefined;
  onRetry?: () => void;
  className?: string;
}) {
  const t = useTranslations();
  if (!message) return null;
  return (
    <div
      role="alert"
      className={cn(
        "flex flex-wrap items-center justify-between gap-2 rounded-md border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800",
        className,
      )}
    >
      <div className="flex items-start gap-2">
        <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-rose-600" />
        <span>{message}</span>
      </div>
      {onRetry ? (
        <button
          type="button"
          onClick={onRetry}
          className="rounded border border-rose-300 bg-white px-2.5 py-1 text-xs font-medium text-rose-700 hover:bg-rose-100"
        >
          {t("common.retry")}
        </button>
      ) : null}
    </div>
  );
}

export function SuccessBanner({
  message,
  className,
}: {
  message: string | null | undefined;
  className?: string;
}) {
  if (!message) return null;
  return (
    <div
      role="status"
      className={cn(
        "flex items-center gap-2 rounded-md border border-emerald-200 bg-emerald-50 px-4 py-2.5 text-sm text-emerald-800",
        className,
      )}
    >
      <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-600" />
      <span>{message}</span>
    </div>
  );
}

export function TenantRequiredState({
  message,
  className,
}: {
  message?: string;
  className?: string;
}) {
  const t = useTranslations();
  const text = message ?? t("common.selectTenant");
  return (
    <div
      className={cn(
        "flex items-center gap-3 rounded-lg border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-900",
        className,
      )}
    >
      <Building2 className="h-4 w-4 shrink-0 text-amber-700" />
      <span>{text}</span>
    </div>
  );
}

export function LoadingState({
  label,
  className,
}: {
  label?: string;
  className?: string;
}) {
  const t = useTranslations();
  return (
    <div className={cn("flex items-center gap-2 py-4 text-sm text-slate-500", className)}>
      <Loader2 className="h-4 w-4 animate-spin text-sky-700" />
      <span>{label ?? t("common.loading")}</span>
    </div>
  );
}

export function EmptyState({
  title,
  description,
  action,
  className,
}: {
  title?: string;
  description?: string;
  action?: ReactNode;
  className?: string;
}) {
  const t = useTranslations();
  return (
    <div
      className={cn(
        "flex flex-col items-center justify-center rounded-lg border border-dashed border-slate-300 bg-white px-6 py-8 text-center",
        className,
      )}
    >
      <Info className="h-6 w-6 text-slate-400" />
      <p className="mt-2 text-sm font-medium text-slate-800">{title ?? t("common.noRecordsFound")}</p>
      {description ? <p className="mt-1 max-w-md text-xs text-slate-500">{description}</p> : null}
      {action ? <div className="mt-4">{action}</div> : null}
    </div>
  );
}
