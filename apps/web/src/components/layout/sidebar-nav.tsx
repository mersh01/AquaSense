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
import { useTranslations } from "next-intl";
import Link from "next/link";
import { usePathname } from "next/navigation";

type NavItem = {
  href: string;
  labelKey: string;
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
  titleKey: string;
  items: NavItem[];
};

const NAV_GROUPS: NavGroup[] = [
  {
    titleKey: "nav.overview",
    items: [{ href: "/", labelKey: "nav.dashboard", icon: LayoutDashboard }],
  },
  {
    titleKey: "nav.operations",
    items: [
      { href: "/admin/customers", labelKey: "nav.customers", icon: Users, permission: Permission.customerRead },
      { href: "/admin/connections", labelKey: "nav.connections", icon: PlugZap, permission: Permission.connectionRead },
      { href: "/admin/devices", labelKey: "nav.devices", icon: Gauge, permission: Permission.deviceRead },
      { href: "/admin/gis", labelKey: "nav.gis", icon: Map, permission: Permission.gisAssetRead },
    ],
  },
  {
    titleKey: "nav.billingFinance",
    items: [
      {
        href: "/admin/billing",
        labelKey: "nav.billing",
        icon: FileSpreadsheet,
        permissionAny: [
          Permission.billingInvoiceRead,
          Permission.billingPeriodRead,
          Permission.billingPeriodManage,
          Permission.tariffRead,
          Permission.tariffManage,
        ],
      },
      { href: "/admin/payments", labelKey: "nav.payments", icon: CreditCard, permission: Permission.paymentRead },
    ],
  },
  {
    titleKey: "nav.fieldSupport",
    items: [
      { href: "/admin/inventory", labelKey: "nav.inventory", icon: Package, permission: Permission.inventoryItemRead },
      {
        href: "/admin/maintenance", labelKey: "nav.maintenance", icon: Wrench,
        permissionAny: [
          Permission.maintenanceRequestRead,
          Permission.maintenanceWorkOrderRead,
          Permission.maintenanceScheduleRead,
        ],
      },
      { href: "/admin/support", labelKey: "nav.support", icon: LifeBuoy, permission: Permission.supportTicketRead },
      { href: "/admin/alerts", labelKey: "nav.alerts", icon: BellRing, permission: Permission.alertRead },
    ],
  },
  {
    titleKey: "nav.governance",
    items: [
      { href: "/admin/organization", labelKey: "nav.organization", icon: Network, permission: Permission.organizationRead },
      { href: "/admin/roles", labelKey: "nav.roles", icon: ShieldCheck, permission: Permission.roleRead },
      { href: "/admin/staff", labelKey: "nav.staff", icon: UserCheck, permission: Permission.staffInvite },
      { href: "/admin/settings", labelKey: "nav.settings", icon: Settings, permission: Permission.tenantSettingsRead },
      { href: "/admin/translations", labelKey: "nav.translations", icon: Languages, permission: Permission.translationManage },
      { href: "/admin/reports", labelKey: "nav.reports", icon: BarChart3, permission: Permission.reportDashboardRead },
      { href: "/admin/national-reports", labelKey: "nav.nationalReports", icon: Globe2, permission: Permission.reportNationalRead },
      { href: "/admin/audit", labelKey: "nav.audit", icon: FileSpreadsheet, permission: Permission.auditLogRead },
      { href: "/admin/workload", labelKey: "nav.workload", icon: Activity, permission: Permission.tenantSettingsRead },
    ],
  },
  {
    titleKey: "nav.portals",
    items: [
      {
        href: "/portal",
        labelKey: "nav.portal",
        icon: UserCheck,
        customerPortalLink: true,
        permissionAny: Object.values(portalPermissions),
      },
      {
        href: "/platform/tenants",
        labelKey: "nav.platformTenants",
        icon: Building2,
        requiresPlatformOperator: true,
      },
    ],
  },
];

export function useVisibleNavigation() {
  const t = useTranslations();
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

  return NAV_GROUPS.map((group) => ({
    title: t(group.titleKey),
    items: group.items.filter(isItemVisible).map((item) => ({ ...item, label: t(item.labelKey) })),
  })).filter((group) => group.items.length > 0);
}

export function SidebarNav({ onNavigate }: { onNavigate?: () => void }) {
  const t = useTranslations();
  const pathname = usePathname();
  const groups = useVisibleNavigation();
  return (
    <nav className="space-y-5 px-3 py-5 text-sm" aria-label={t("nav.primary")}>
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
