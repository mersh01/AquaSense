"use client";

import { PageHeader } from "@/components/shared";
import { TenantAccess } from "@/components/shared/tenant-access";
import { CustomerPortal } from "@/features/portal/customer-portal";

export default function CustomerPortalPage() {
  return (
    <div className="space-y-6">
      <PageHeader
        title="Customer Portal"
        description="Check your water use, review invoices and follow up on requests."
      />
      <TenantAccess>{(tenantId) => <CustomerPortal tenantId={tenantId} />}</TenantAccess>
    </div>
  );
}
