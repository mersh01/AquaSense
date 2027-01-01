"use client";

import { PageHeader } from "@/components/shared";
import { TenantAccess } from "@/components/shared/tenant-access";
import { TicketQueues } from "@/features/support/ticket-queues";
import { Permission } from "@/lib/permissions";
import { useTranslations } from "next-intl";

export default function SupportAdminPage() {
  const t = useTranslations();
  return (
    <div className="space-y-6">
      <PageHeader title={t("support.title")} />
      <TenantAccess permission={Permission.supportTicketRead}>
        {(tenantId) => <TicketQueues tenantId={tenantId} />}
      </TenantAccess>
    </div>
  );
}
