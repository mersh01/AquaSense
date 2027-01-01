"use client";

import { EmptyState } from "@/components/shared/feedback";
import { TenantAccess } from "@/components/shared/tenant-access";
import { Indicators } from "@/features/monitoring/indicators";
import { OpenAlerts } from "@/features/monitoring/open-alerts";
import type { PlatformInfo } from "@/lib/api/client";
import { useActiveTenantId, useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { ArrowUpRight } from "lucide-react";
import { useTranslations } from "next-intl";
import Link from "next/link";
import { useVisibleNavigation } from "./sidebar-nav";

export function HomeModuleLinks({ platform }: { platform: PlatformInfo | null }) {
  const t = useTranslations();
  const tenantId = useActiveTenantId();
  const { can } = useTenantPermissions(tenantId);
  const items = useVisibleNavigation().flatMap(({ items }) => items).filter(({ href }) => href !== "/");
  const alerts = tenantId && can(Permission.alertRead)
    ? <div className="panel"><OpenAlerts tenantId={tenantId} /></div> : null;
  return (
    <div className="space-y-6">
      <header className="relative isolate overflow-hidden rounded-2xl bg-[var(--ink)] px-6 py-7 text-white sm:p-8">
        <div aria-hidden className="absolute inset-y-0 right-0 -z-20 w-1/2 bg-[url('/reservoir.svg')] bg-cover bg-[center_43%]" />
        <div aria-hidden className="absolute inset-0 -z-10 bg-gradient-to-r from-[var(--ink)] via-[var(--ink)] to-transparent" />
        <h1 className="text-3xl font-semibold tracking-tight">{t("common.dashboard")}</h1>
        <p className="mt-2 flex items-center gap-2 text-sm text-sky-50">
          <span className={`h-2 w-2 rounded-full ${platform ? "bg-teal-300" : "bg-amber-300"}`} />
          {platform ? t("public.signIn.apiOnline") : t("public.signIn.apiOffline")}
        </p>
      </header>
      <TenantAccess>
        {(id) => can(Permission.reportDashboardRead)
          ? <Indicators tenantId={id} side={alerts} />
          : alerts ?? (!items.length && <EmptyState title={t("common.noModules")} description={t("common.askAdmin")} />)}
      </TenantAccess>
      {items.length > 0 && (
        <section>
          <h2 className="mb-3 text-lg font-semibold">{t("common.workAreas")}</h2>
          <ul className="grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
            {items.map(({ href, label, icon: Icon }) => (
              <li key={href}>
                <Link href={href} className="group flex items-center gap-3 rounded-xl border border-slate-200 bg-white p-4 text-sm font-medium transition hover:border-sky-400 hover:shadow-sm">
                  <Icon className="text-sky-700" size={19} />{label}
                  <ArrowUpRight className="ml-auto text-slate-400 group-hover:text-sky-700" size={16} />
                </Link>
              </li>
            ))}
          </ul>
        </section>
      )}
      {platform && <p className="text-xs text-slate-500">{platform.name} · {platform.version} · {platform.apiBasePath}</p>}
    </div>
  );
}
