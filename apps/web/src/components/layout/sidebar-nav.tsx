"use client";

import { useIsPlatformOperator, useHasPortalAccess } from "@/lib/hooks/use-session-roles";
import { useActiveTenantId, useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission, portalPermissions } from "@/lib/permissions";
import { cn } from "@/lib/utils";
import {
  Activity,
  BarChart3,
  BellRing,
  Building2,
  CreditCard,
  FileSpreadsheet,
  Globe2,
  Languages,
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
          Permission.billingPeriodRead,
          Permission.billingPeriodManage,
          Permission.tariffRead,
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
      {
        href: "/admin/maintenance", label: "Maintenance", icon: Wrench,
        permissionAny: [
          Permission.maintenanceRequestRead,
          Permission.maintenanceWorkOrderRead,
          Permission.maintenanceScheduleRead,
        ],
      },
      { href: "/admin/support", label: "Support", icon: LifeBuoy, permission: Permission.supportTicketRead },
      { href: "/admin/alerts", label: "Alerts", icon: BellRing, permission: Permission.alertRead },
    ],
  },
  {
    title: "Governance & System",
    items: [
      { href: "/admin/organization", label: "Organization", icon: Network, permission: Permission.organizationRead },
      { href: "/admin/roles", label: "Roles & Users", icon: ShieldCheck, permission: Permission.roleRead },
      { href: "/admin/staff", label: "Staff invitations", icon: UserCheck, permission: Permission.staffInvite },
      { href: "/admin/settings", label: "Tenant Settings", icon: Settings, permission: Permission.tenantSettingsRead },
      { href: "/admin/translations", label: "Translations", icon: Languages, permission: Permission.translationManage },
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
        permissionAny: Object.values(portalPermissions),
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

export function useVisibleNavigation() {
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

  return NAV_GROUPS.map((group) => ({ ...group, items: group.items.filter(isItemVisible) }))
    .filter((group) => group.items.length > 0);
}

export function SidebarNav({ onNavigate }: { onNavigate?: () => void }) {
  const pathname = usePathname();
  const groups = useVisibleNavigation();
  return (
    <nav className="space-y-5 px-3 py-5 text-sm" aria-label="Primary navigation">
      {groups.map((group) => {

        return (
          <div key={group.title}>
            <p className="px-3 text-[10px] font-semibold uppercase tracking-[.14em] text-slate-500">
              {group.title}
            </p>
            <ul className="mt-1.5 space-y-0.5">
              {group.items.map((item) => {
                const Icon = item.icon;
                const active =
                  item.href === "/"
                    ? pathname === "/"
                    : pathname === item.href || pathname.startsWith(`${item.href}/`);
                return (
                  <li key={item.href}>
                    <Link
                      href={item.href}
                      aria-current={active ? "page" : undefined}
                      onClick={onNavigate}
                      className={cn(
                        "flex min-h-10 items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium transition-colors",
                        active
                          ? "bg-sky-100 text-sky-900"
                          : "text-slate-600 hover:bg-slate-100 hover:text-slate-900",
                      )}
                    >
                      <Icon
                        className={cn(
                          "h-[18px] w-[18px] shrink-0",
                          active ? "text-sky-700" : "text-slate-500",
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
