"use client";

import { useOidcEnabled } from "@/components/providers/session-provider";
import { listPlatformTenants } from "@/lib/api/platform-tenants";
import { clearDevTenantId, setDevTenantId } from "@/lib/dev/tenant-session";
import { useActiveTenantId, useTenantMemberships } from "@/lib/hooks/use-tenant";
import { useQuery } from "@tanstack/react-query";
import { Building2, X } from "lucide-react";
import { useTranslations } from "next-intl";
import { useEffect } from "react";

export function ActiveTenantPicker() {
  const t = useTranslations();
  const oidc = useOidcEnabled();
  const activeTenantId = useActiveTenantId();

  const membershipsQuery = useTenantMemberships(!oidc);
  const memberships = membershipsQuery.isSuccess ? membershipsQuery.data : undefined;
  const localTenants = useQuery({
    queryKey: ["platform-tenants", "local-picker"],
    queryFn: listPlatformTenants,
    enabled: !oidc && membershipsQuery.isError,
    retry: false,
  });

  useEffect(() => {
    if (!memberships?.length) {
      if (oidc && activeTenantId && (membershipsQuery.isSuccess || membershipsQuery.isError)) {
        clearDevTenantId();
      }
      if (!oidc && localTenants.data?.length && !localTenants.data.some((tenant) => tenant.id === activeTenantId)) {
        setDevTenantId(localTenants.data[0].id);
      }
      return;
    }
    const valid = activeTenantId && memberships.some((m) => m.tenantId === activeTenantId);
    if (!valid) {
      setDevTenantId(memberships[0].tenantId);
    }
  }, [activeTenantId, memberships, membershipsQuery.isSuccess, membershipsQuery.isError, oidc, localTenants.data]);

  if (memberships?.length) {
    const selectedValue = memberships.some((m) => m.tenantId === activeTenantId)
      ? (activeTenantId ?? memberships[0].tenantId)
      : memberships[0].tenantId;

    return (
      <div className="flex items-center gap-1.5">
        <Building2 className="hidden h-4 w-4 shrink-0 text-slate-400 sm:block" aria-hidden="true" />
        <select
          aria-label={t("common.activeTenant")}
          className="min-w-0 flex-1 truncate rounded-lg border border-slate-200 bg-white px-2 py-2 text-sm font-medium text-slate-800"
          value={selectedValue}
          onChange={(event) => setDevTenantId(event.target.value)}
        >
          {memberships.map((row) => (
            <option key={row.tenantId} value={row.tenantId}>
              {row.tenantName} ({row.tenantCode})
            </option>
          ))}
        </select>
      </div>
    );
  }

  if (membershipsQuery.isLoading) {
    return (
      <span className="text-xs text-slate-400" aria-live="polite">
        {t("common.loadingTenants")}
      </span>
    );
  }

  if (oidc) {
    return membershipsQuery.isError ? (
      <button className="text-xs font-medium text-sky-800" onClick={() => void membershipsQuery.refetch()}>
        {t("common.retryTenants")}
      </button>
    ) : <span className="text-xs text-slate-600">{t("common.noMemberships")}</span>;
  }

  if (localTenants.data?.length) {
    const selectedValue = localTenants.data.some((tenant) => tenant.id === activeTenantId)
      ? (activeTenantId ?? localTenants.data[0].id)
      : localTenants.data[0].id;
    return (
      <div className="flex items-center gap-1.5">
        <Building2 className="hidden h-4 w-4 shrink-0 text-slate-400 sm:block" aria-hidden="true" />
        <select
          aria-label={t("common.activeTenant")}
          className="min-w-0 flex-1 truncate rounded-lg border border-slate-200 bg-white px-2 py-2 text-sm font-medium text-slate-800"
          value={selectedValue}
          onChange={(event) => setDevTenantId(event.target.value)}
        >
          {localTenants.data.map((tenant) => (
            <option key={tenant.id} value={tenant.id}>
              {tenant.name} ({tenant.code})
            </option>
          ))}
        </select>
        {activeTenantId ? (
          <button
            type="button"
            onClick={() => clearDevTenantId()}
            className="rounded p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
            aria-label={t("common.clearTenant")}
          >
            <X className="h-3.5 w-3.5" />
          </button>
        ) : null}
      </div>
    );
  }

  return (
    <span className="text-xs text-slate-600">
      {localTenants.isLoading ? t("common.loadingUtilities") : t("common.noUtilities")}
    </span>
  );
}
