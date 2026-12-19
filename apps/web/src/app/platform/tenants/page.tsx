"use client";

import { useOidcEnabled } from "@/components/providers/session-provider";
import { EmptyState, LoadingState, PageHeader } from "@/components/shared";
import { TenantDirectory } from "@/features/platform-tenants/tenant-directory";
import { useIsPlatformOperator } from "@/lib/hooks/use-session-roles";
import { useSession } from "next-auth/react";

export default function PlatformTenantsPage() {
  const oidc = useOidcEnabled();
  return (
    <div className="space-y-5">
      <PageHeader title="Platform tenants" backHref="/" backLabel="Home"
        description="Manage utilities, memberships, workload quotas and national reporting across the platform." />
      {oidc ? <OperatorDirectory /> : <TenantDirectory />}
    </div>
  );
}

function OperatorDirectory() {
  const { status } = useSession();
  const operator = useIsPlatformOperator();
  if (status === "loading") return <LoadingState label="Checking access…" />;
  if (!operator) return <EmptyState title="Platform operator access required" />;
  return <TenantDirectory />;
}
