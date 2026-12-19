"use client";

import { TenantAccess } from "@/components/shared/tenant-access";
import { InvoiceDetails } from "@/features/billing/invoice-details";
import { Permission } from "@/lib/permissions";
import { useParams } from "next/navigation";

export default function InvoiceDetailPage() {
  const { invoiceId } = useParams<{ invoiceId: string }>();
  return (
    <TenantAccess permission={Permission.billingInvoiceRead}>
      {(tenantId) => <InvoiceDetails key={invoiceId} tenantId={tenantId} invoiceId={invoiceId} />}
    </TenantAccess>
  );
}
