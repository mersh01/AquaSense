"use client";

import { PageHeader } from "@/components/shared";
import { TenantAccess } from "@/components/shared/tenant-access";
import { TicketQueues } from "@/features/support/ticket-queues";
import { Permission } from "@/lib/permissions";

export default function SupportAdminPage() {
  return (
    <div className="space-y-6">
      <PageHeader title="Support" />
      <TenantAccess permission={Permission.supportTicketRead}>
        {(tenantId) => <TicketQueues tenantId={tenantId} />}
      </TenantAccess>
    </div>
  );
}
