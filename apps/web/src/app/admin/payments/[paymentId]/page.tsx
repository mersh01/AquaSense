"use client";

import { TenantAccess } from "@/components/shared/tenant-access";
import { PaymentDetails } from "@/features/payments/payment-details";
import { Permission } from "@/lib/permissions";
import { useParams } from "next/navigation";

export default function PaymentDetailPage() {
  const { paymentId } = useParams<{ paymentId: string }>();
  return (
    <TenantAccess permission={Permission.paymentRead}>
      {(tenantId) => <PaymentDetails key={paymentId} tenantId={tenantId} paymentId={paymentId} />}
    </TenantAccess>
  );
}
