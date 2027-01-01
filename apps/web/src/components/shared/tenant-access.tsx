"use client";

import { useActiveTenantId, useTenantPermissions } from "@/lib/hooks/use-tenant";
import { useQueryClient } from "@tanstack/react-query";
import { useTranslations } from "next-intl";
import { Fragment, type ReactNode } from "react";
import { EmptyState, ErrorAlert, LoadingState, TenantRequiredState } from "./feedback";

export function TenantAccess({ permission, children }: {
  permission?: string;
  children: (tenantId: string) => ReactNode;
}) {
  const t = useTranslations();
  const tenantId = useActiveTenantId();
  const access = useTenantPermissions(tenantId);
  const client = useQueryClient();
  if (!tenantId) return <TenantRequiredState />;
  if (access.isLoading) return <LoadingState label={t("common.checkingAccess")} />;
  if (access.isError && !access.isFallback) {
    return <ErrorAlert
      message={access.authDenied ? t("common.accessDenied") : t("common.unableAccess")}
      onRetry={() => void client.invalidateQueries({ queryKey: ["tenant-permissions", tenantId] })}
    />;
  }
  if (permission && !access.can(permission)) {
    return <EmptyState title={t("common.accessUnavailable")} description={t("common.cannotViewModule")} />;
  }
  return <Fragment key={tenantId}>{children(tenantId)}</Fragment>;
}
