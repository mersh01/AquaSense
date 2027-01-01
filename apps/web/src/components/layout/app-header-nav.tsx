"use client";

import { LanguagePicker } from "@/components/layout/language-picker";
import { NotificationCenter } from "@/components/shared/notification-center";
import { ActiveTenantPicker } from "@/components/tenant/active-tenant-picker";
import { Menu } from "lucide-react";
import { useTranslations } from "next-intl";
import Link from "next/link";
import { AuthNav } from "./auth-nav";
import { Brand } from "./brand";
import { ModuleSearch } from "./module-search";

export function AppHeaderNav({ oidcEnabled, onToggleSidebar }: {
  oidcEnabled: boolean;
  onToggleSidebar: () => void;
}) {
  const t = useTranslations();
  return (
    <header className="sticky top-0 z-30 border-b border-slate-200 bg-white">
      <div className="mx-auto flex max-w-[1680px] flex-wrap items-center gap-x-1 px-3 sm:gap-x-3 sm:px-5 lg:gap-x-5 lg:px-0">
        <div className="flex h-16 items-center gap-1 lg:w-60 lg:border-r lg:pl-6">
          <button onClick={onToggleSidebar} className="rounded-lg p-2 hover:bg-slate-100 lg:hidden" aria-label={t("common.openNavigation")}>
            <Menu size={20} />
          </button>
          <Link href="/" className="flex"><Brand /></Link>
        </div>
        <div className="ml-auto flex items-center lg:ml-0"><ModuleSearch /></div>
        <div className="order-last w-full pb-3 md:order-none md:ml-auto md:w-52 md:pb-0 xl:w-64">
          <ActiveTenantPicker />
        </div>
        <NotificationCenter />
        <LanguagePicker compact />
        <div className="shrink-0 lg:pr-6"><AuthNav oidcEnabled={oidcEnabled} /></div>
      </div>
    </header>
  );
}
