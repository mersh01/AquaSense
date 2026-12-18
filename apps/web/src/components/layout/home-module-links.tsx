"use client";

import { ChartContainer, StatisticsCard } from "@/components/shared";
import { getOperationalIndicators } from "@/lib/api/reports";
import { useIsPlatformOperator } from "@/lib/hooks/use-session-roles";
import { useActiveTenantId, useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { formatNumber } from "@/lib/utils";
import { useQuery } from "@tanstack/react-query";
import { BellRing, CreditCard, Gauge, PlugZap, Users } from "lucide-react";
import Link from "next/link";

type WorkArea = {
  href: string;
  label: string;
  permission?: string;
  permissionAny?: string[];
  requiresPlatformOperator?: boolean;
};

const WORK_AREAS: WorkArea[] = [
  { href: "/admin/customers", label: "Customers", permission: Permission.customerRead },
  { href: "/admin/connections", label: "Connections", permission: Permission.connectionRead },
  { href: "/admin/devices", label: "Devices & Meters", permission: Permission.deviceRead },
  { href: "/admin/gis", label: "GIS & Network", permission: Permission.gisAssetRead },
  {
    href: "/admin/billing",
    label: "Billing & Tariffs",
    permissionAny: [
      Permission.billingInvoiceRead,
      Permission.billingPreviewRead,
      Permission.tariffManage,
    ],
  },
  { href: "/admin/payments", label: "Payments & Ledger", permission: Permission.paymentRead },
  { href: "/admin/inventory", label: "Inventory", permission: Permission.inventoryItemRead },
  { href: "/admin/maintenance", label: "Maintenance", permission: Permission.maintenanceWorkOrderRead },
  { href: "/admin/support", label: "Support", permission: Permission.supportTicketRead },
  { href: "/admin/alerts", label: "Alerts", permission: Permission.alertRead },
  { href: "/admin/organization", label: "Organization", permission: Permission.organizationRead },
  { href: "/admin/roles", label: "Roles & Users", permission: Permission.roleRead },
  { href: "/admin/settings", label: "Tenant Settings", permission: Permission.tenantSettingsRead },
  { href: "/admin/reports", label: "Reports", permission: Permission.reportDashboardRead },
  { href: "/admin/audit", label: "Audit Logs", permission: Permission.auditLogRead },
  {
    href: "/portal",
    label: "Customer Portal",
    permissionAny: [
      Permission.portalAccountSelfRead,
      Permission.portalInvoiceSelfRead,
      Permission.portalConsumptionSelfRead,
    ],
  },
  { href: "/platform/tenants", label: "Platform Tenants", requiresPlatformOperator: true },
];

export function HomeModuleLinks() {
  const tenantId = useActiveTenantId();
  const { can, canAny, isLoading, authDenied } = useTenantPermissions(tenantId);
  const isPlatformOperator = useIsPlatformOperator();

  const indicatorsQuery = useQuery({
    queryKey: ["dashboard-indicators", tenantId],
    queryFn: () => getOperationalIndicators(tenantId!),
    enabled: Boolean(tenantId) && can(Permission.reportDashboardRead),
    retry: false,
  });

  const ind = indicatorsQuery.data;
  const visibleAreas = WORK_AREAS.filter((item) => {
    if (item.requiresPlatformOperator) {
      return isPlatformOperator;
    }
    if (!item.permission && !item.permissionAny?.length) {
      return true;
    }
    if (!tenantId || isLoading || authDenied) {
      return false;
    }
    if (item.permissionAny?.length) {
      return canAny(...item.permissionAny);
    }
    return can(item.permission!);
  });

  return (
    <div className="space-y-6">
      {tenantId && ind ? (
        <>
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-5">
            <StatisticsCard
              label="Customers"
              value={formatNumber(ind.totalCustomers, 0)}
              icon={<Users className="h-4 w-4" />}
            />
            <StatisticsCard
              label="Active Connections"
              value={`${formatNumber(ind.activeConnections, 0)} / ${formatNumber(ind.totalConnections, 0)}`}
              icon={<PlugZap className="h-4 w-4" />}
              tone="sky"
            />
            <StatisticsCard
              label="Installed Meters"
              value={`${formatNumber(ind.installedMeters, 0)} / ${formatNumber(ind.totalMeters, 0)}`}
              icon={<Gauge className="h-4 w-4" />}
            />
            <StatisticsCard
              label="Outstanding Billed"
              value={`${ind.outstandingBilledAmount} ${ind.currencyCode ?? "ETB"}`}
              subtitle={`${ind.issuedInvoiceCount} issued invoices`}
              icon={<CreditCard className="h-4 w-4" />}
              tone="emerald"
            />
            <StatisticsCard
              label="Open Alerts"
              value={formatNumber(ind.openAlertCount, 0)}
              icon={<BellRing className="h-4 w-4" />}
              tone={ind.openAlertCount > 0 ? "rose" : "default"}
            />
          </div>

          <ChartContainer
            title="Billing & Collection Snapshot"
            subtitle={`Billed consumption: ${ind.billedConsumption} ${ind.consumptionUnit ?? "m3"}`}
            unit={ind.currencyCode ?? "ETB"}
            data={[
              {
                label: "Total Billed",
                value: Number(ind.totalBilledAmount || 0),
                colorClass: "bg-sky-600",
              },
              {
                label: "Total Paid",
                value: Number(ind.totalPaidAmount || 0),
                colorClass: "bg-emerald-600",
              },
              {
                label: "Outstanding",
                value: Number(ind.outstandingBilledAmount || 0),
                colorClass: "bg-amber-500",
              },
            ]}
          />
        </>
      ) : null}

      <div className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm">
        <h2 className="text-sm font-semibold text-slate-900">Work Areas</h2>
        <p className="mt-1 text-xs text-slate-500">
          Select a tenant in the header, then open any authorized module.
        </p>
        <ul className="mt-3 grid gap-2 sm:grid-cols-2 lg:grid-cols-4">
          {visibleAreas.map((item) => (
            <li key={item.href}>
              <Link
                href={item.href}
                className="block rounded-md border border-slate-200 px-3 py-2 text-sm font-medium text-sky-800 transition-colors hover:border-sky-300 hover:bg-sky-50"
              >
                {item.label}
              </Link>
            </li>
          ))}
        </ul>
      </div>
    </div>
  );
}
