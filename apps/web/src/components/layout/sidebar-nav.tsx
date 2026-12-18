"use client";

import { useIsPlatformOperator, useHasPortalAccess } from "@/lib/hooks/use-session-roles";
import { useActiveTenantId, useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { cn } from "@/lib/utils";
import {
  Activity,
  BarChart3,
  BellRing,
  Building2,
  CreditCard,
  FileSpreadsheet,
  Globe2,
  Gauge,
  LayoutDashboard,
  LifeBuoy,
  Map,
  Network,
  Package,
  PlugZap,
  Settings,
  ShieldCheck,
  UserCheck,
  Users,
  Wrench,
  type LucideIcon,
} from "lucide-react";
import Link from "next/link";
import { usePathname } from "next/navigation";

type NavItem = {
  href: string;
  label: string;
  icon: LucideIcon;
  permission?: string;
  /** Show when the user has any of these codes (UI only). */
  permissionAny?: string[];
  /** Keycloak realm role PLATFORM_OPERATOR (UI only). */
  requiresPlatformOperator?: boolean;
  /** Customer portal entry (tenant portal permissions or CUSTOMER_PORTAL realm role). */
  customerPortalLink?: boolean;
};

type NavGroup = {
  title: string;
  items: NavItem[];
};

const NAV_GROUPS: NavGroup[] = [
  {
    title: "Overview",
    items: [{ href: "/", label: "Dashboard", icon: LayoutDashboard }],
  },
  {
    title: "Operations",
    items: [
      { href: "/admin/customers", label: "Customers", icon: Users, permission: Permission.customerRead },
      { href: "/admin/connections", label: "Connections", icon: PlugZap, permission: Permission.connectionRead },
      { href: "/admin/devices", label: "Devices & Meters", icon: Gauge, permission: Permission.deviceRead },
      { href: "/admin/gis", label: "GIS & Network", icon: Map, permission: Permission.gisAssetRead },
    ],
  },
  {
    title: "Billing & Finance",
    items: [
      {
        href: "/admin/billing",
        label: "Billing & Tariffs",
        icon: FileSpreadsheet,
        permissionAny: [
          Permission.billingInvoiceRead,
          Permission.billingPreviewRead,
          Permission.tariffManage,
        ],
      },
      { href: "/admin/payments", label: "Payments & Ledger", icon: CreditCard, permission: Permission.paymentRead },
    ],
  },
  {
    title: "Field & Support",
    items: [
      { href: "/admin/inventory", label: "Inventory", icon: Package, permission: Permission.inventoryItemRead },
      { href: "/admin/maintenance", label: "Maintenance", icon: Wrench, permission: Permission.maintenanceWorkOrderRead },
      { href: "/admin/support", label: "Support", icon: LifeBuoy, permission: Permission.supportTicketRead },
      { href: "/admin/alerts", label: "Alerts", icon: BellRing, permission: Permission.alertRead },
    ],
  },
  {
    title: "Governance & System",
    items: [
      { href: "/admin/organization", label: "Organization", icon: Network, permission: Permission.organizationRead },
      { href: "/admin/roles", label: "Roles & Users", icon: ShieldCheck, permission: Permission.roleRead },
      { href: "/admin/settings", label: "Tenant Settings", icon: Settings, permission: Permission.tenantSettingsRead },
      { href: "/admin/reports", label: "Reports", icon: BarChart3, permission: Permission.reportDashboardRead },
      { href: "/admin/national-reports", label: "National Reports", icon: Globe2, permission: Permission.reportNationalRead },
      { href: "/admin/audit", label: "Audit Logs", icon: FileSpreadsheet, permission: Permission.auditLogRead },
      { href: "/admin/workload", label: "Workload & Quotas", icon: Activity, permission: Permission.tenantSettingsRead },
    ],
  },
  {
    title: "Portals",
    items: [
      {
        href: "/portal",
        label: "Customer Portal",
        icon: UserCheck,
        customerPortalLink: true,
        permissionAny: [
          Permission.portalAccountSelfRead,
          Permission.portalInvoiceSelfRead,
          Permission.portalConsumptionSelfRead,
        ],
      },
      {
        href: "/platform/tenants",
        label: "Platform Tenants",
        icon: Building2,
        requiresPlatformOperator: true,
      },
    ],
  },
];

export function SidebarNav({ onNavigate }: { onNavigate?: () => void }) {
  const pathname = usePathname();
  const tenantId = useActiveTenantId();
  const { can, canAny, isLoading, authDenied } = useTenantPermissions(tenantId);
  const isPlatformOperator = useIsPlatformOperator();
  const hasPortalRealmRole = useHasPortalAccess();

  function isItemVisible(item: NavItem): boolean {
    if (item.requiresPlatformOperator) {
      return isPlatformOperator;
    }
    const gated = item.permissionAny?.length ? item.permissionAny : item.permission;
    if (!gated && !item.customerPortalLink) {
      return true;
    }
    if (!tenantId) {
      return false;
    }
    if (isLoading) {
      return false;
    }
    if (authDenied) {
      return false;
    }
    if (item.customerPortalLink) {
      return (
        hasPortalRealmRole ||
        (item.permissionAny?.length ? canAny(...item.permissionAny) : false)
      );
    }
    if (item.permissionAny?.length) {
      return canAny(...item.permissionAny);
    }
    return can(item.permission!);
  }

  return (
    <nav className="space-y-5 px-3 py-4 text-sm" aria-label="Primary navigation">
      {NAV_GROUPS.map((group) => {
        const visibleItems = group.items.filter(isItemVisible);
        if (visibleItems.length === 0) return null;

        return (
          <div key={group.title}>
            <p className="px-2.5 text-[11px] font-semibold uppercase tracking-wider text-slate-400">
              {group.title}
            </p>
            <ul className="mt-1.5 space-y-0.5">
              {visibleItems.map((item) => {
                const Icon = item.icon;
                const active =
                  item.href === "/"
                    ? pathname === "/"
                    : pathname === item.href || pathname.startsWith(`${item.href}/`);
                return (
                  <li key={item.href}>
                    <Link
                      href={item.href}
                      onClick={onNavigate}
                      className={cn(
                        "flex items-center gap-2.5 rounded-md px-2.5 py-1.5 text-sm font-medium transition-colors",
                        active
                          ? "bg-sky-50 text-sky-800"
                          : "text-slate-600 hover:bg-slate-100 hover:text-slate-900",
                      )}
                    >
                      <Icon
                        className={cn(
                          "h-4 w-4 shrink-0",
                          active ? "text-sky-700" : "text-slate-400",
                        )}
                      />
                      <span className="truncate">{item.label}</span>
                    </Link>
                  </li>
                );
              })}
            </ul>
          </div>
        );
      })}
    </nav>
  );
}
