"use client";

import { TenantAccess } from "@/components/shared/tenant-access";
import { TicketDetail } from "@/features/support/ticket-detail";
import { Permission } from "@/lib/permissions";
import { useParams } from "next/navigation";

export default function SupportTicketDetailPage() {
  const { id } = useParams<{ id: string }>();
  return (
    <TenantAccess permission={Permission.supportTicketRead}>
      {(tenantId) => <TicketDetail key={id} tenantId={tenantId} ticketId={id} />}
    </TenantAccess>
  );
}
