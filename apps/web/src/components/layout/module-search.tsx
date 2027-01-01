"use client";

import { ArrowUpRight, Search, X } from "lucide-react";
import { useTranslations } from "next-intl";
import Link from "next/link";
import { useEffect, useRef, useState } from "react";
import { useVisibleNavigation } from "./sidebar-nav";

export function ModuleSearch() {
  const t = useTranslations();
  const dialog = useRef<HTMLDialogElement>(null);
  const firstMatch = useRef<HTMLAnchorElement>(null);
  const [text, setText] = useState("");
  const groups = useVisibleNavigation();
  const matches = groups.flatMap(({ items }) => items)
    .filter(({ label }) => label.toLowerCase().includes(text.trim().toLowerCase()));

  useEffect(() => {
    function shortcut(event: KeyboardEvent) {
      if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === "k") {
        event.preventDefault();
        dialog.current?.showModal();
      }
    }
    window.addEventListener("keydown", shortcut);
    return () => window.removeEventListener("keydown", shortcut);
  }, []);

  return (
    <>
      <button type="button" aria-label={t("common.findModule")} aria-keyshortcuts="Control+k Meta+k"
        onClick={() => dialog.current?.showModal()}
        className="flex h-10 items-center gap-2 rounded-lg px-2 text-sm text-slate-500 hover:bg-slate-100 md:w-52 md:border md:border-slate-200 md:bg-slate-50 md:px-3 xl:w-80">
        <Search size={17} />
        <span className="hidden md:block">{t("common.findModule")}</span>
        <kbd className="ml-auto hidden rounded border bg-white px-1 text-xs md:block">Ctrl K</kbd>
      </button>
      <dialog ref={dialog} aria-label={t("common.findModule")} onClose={() => setText("")}
        className="mx-auto mt-[12dvh] w-[min(32rem,92vw)] rounded-2xl p-0 shadow-xl">
        <div className="flex items-center gap-3 border-b px-4 py-3">
          <Search size={18} />
          <input type="search" aria-label={t("common.searchModules")} placeholder={t("common.searchModules")} value={text}
            onChange={(e) => setText(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === "Enter") firstMatch.current?.click();
              if (e.key === "ArrowDown") firstMatch.current?.focus();
            }}
            className="min-w-0 flex-1 rounded p-1" />
          <button onClick={() => dialog.current?.close()} aria-label={t("common.closeSearch")}><X size={19} /></button>
        </div>
        <div className="max-h-[55dvh] overflow-y-auto p-2">
          {matches.length === 0 && <p role="status" className="p-4 text-sm">{t("common.noMatchingModules")}</p>}
          {matches.map(({ href, label, icon: Icon }, i) => (
            <Link key={href} ref={i === 0 ? firstMatch : undefined} href={href}
              onClick={() => dialog.current?.close()}
              className="flex items-center gap-3 rounded-lg p-3 text-sm font-medium hover:bg-sky-50 focus:bg-sky-50">
              <Icon size={17} />{label}<ArrowUpRight size={16} className="ml-auto text-slate-400" />
            </Link>
          ))}
        </div>
      </dialog>
    </>
  );
}
