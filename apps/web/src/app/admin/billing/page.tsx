"use client";

import { PageHeader } from "@/components/shared";
import { TenantAccess } from "@/components/shared/tenant-access";
import { BillingWorkspace } from "@/features/billing/billing-workspace";

export default function BillingAdminPage() {
  return (
    <div className="space-y-5">
      <PageHeader title="Billing" description="Review invoices, preview charges and manage tariffs by billing period." />
      <TenantAccess>{(tenantId) => <BillingWorkspace tenantId={tenantId} />}</TenantAccess>
    </div>
  );
}
