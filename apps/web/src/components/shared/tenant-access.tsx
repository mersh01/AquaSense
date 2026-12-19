"use client";

import { useActiveTenantId, useTenantPermissions } from "@/lib/hooks/use-tenant";
import { useQueryClient } from "@tanstack/react-query";
import { Fragment, type ReactNode } from "react";
import { EmptyState, ErrorAlert, LoadingState, TenantRequiredState } from "./feedback";

export function TenantAccess({ permission, children }: {
  permission?: string;
  children: (tenantId: string) => ReactNode;
}) {
  const tenantId = useActiveTenantId();
  const access = useTenantPermissions(tenantId);
  const client = useQueryClient();
  if (!tenantId) return <TenantRequiredState />;
  if (access.isLoading) return <LoadingState label="Checking access…" />;
  if (access.isError && !access.isFallback) {
    return <ErrorAlert
      message={access.authDenied ? "Access denied. Check your sign-in and tenant selection." : "Unable to check your access."}
      onRetry={() => void client.invalidateQueries({ queryKey: ["tenant-permissions", tenantId] })}
    />;
  }
  if (permission && !access.can(permission)) {
    return <EmptyState title="Access unavailable" description="Your account cannot view this module for the selected tenant." />;
  }
  return <Fragment key={tenantId}>{children(tenantId)}</Fragment>;
}
