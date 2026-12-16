"use client";

import Link from "next/link";

const MODULES = [
  { href: "/admin/customers", label: "Customers" },
  { href: "/admin/connections", label: "Connections" },
  { href: "/admin/devices", label: "Devices" },
  { href: "/admin/billing", label: "Billing" },
  { href: "/admin/payments", label: "Payments" },
  { href: "/admin/inventory", label: "Inventory" },
  { href: "/admin/maintenance", label: "Maintenance" },
  { href: "/admin/support", label: "Support" },
  { href: "/admin/organization", label: "Organization" },
  { href: "/admin/audit", label: "Audit" },
  { href: "/admin/reports", label: "Reports" },
  { href: "/admin/national-reports", label: "National reports" },
  { href: "/admin/alerts", label: "Alerts" },
  { href: "/portal", label: "Customer portal" },
  { href: "/platform/tenants", label: "Platform tenants" },
] as const;

export function HomeModuleLinks() {
  return (
    <div className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm">
      <h2 className="text-sm font-medium text-slate-800">Work areas</h2>
      <p className="mt-1 text-xs text-slate-500">
        Select a tenant in the header, then open a module. Access still depends on your permissions.
      </p>
      <ul className="mt-3 grid gap-2 sm:grid-cols-2 lg:grid-cols-3">
        {MODULES.map((item) => (
          <li key={item.href}>
            <Link
              href={item.href}
              className="block rounded-md border border-slate-100 px-3 py-2 text-sm font-medium text-sky-800 hover:bg-sky-50"
            >
              {item.label}
            </Link>
          </li>
        ))}
      </ul>
    </div>
  );
}