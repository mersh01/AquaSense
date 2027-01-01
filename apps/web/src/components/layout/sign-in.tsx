"use client";

import { LanguagePicker } from "@/components/layout/language-picker";
import { ArrowRight, Loader2, ShieldCheck } from "lucide-react";
import { useTranslations } from "next-intl";
import { useSearchParams } from "next/navigation";
import { useState } from "react";
import { signInAction } from "./auth-actions";
import { AuthNav } from "./auth-nav";
import { Brand } from "./brand";

export function SignInButton({ label, callbackUrl = null, renew = false }: {
  label?: string;
  callbackUrl?: string | null;
  renew?: boolean;
}) {
  const t = useTranslations();
  const [pending, setPending] = useState(false);
  const [failed, setFailed] = useState(false);

  async function start() {
    setPending(true);
    setFailed(false);
    try {
      await signInAction(callbackUrl, renew);
    } catch {
      setFailed(true);
      setPending(false);
    }
  }

  return (
    <div>
      <button
        type="button"
        onClick={() => void start()}
        disabled={pending}
        className="flex min-h-14 w-full items-center justify-between gap-4 rounded-xl bg-[var(--brand)] px-5 font-semibold text-white shadow-md shadow-sky-900/10 transition hover:bg-sky-900 disabled:opacity-70"
      >
        {pending ? t("public.signIn.connecting") : (label ?? t("public.signIn.submit"))}
        {pending ? <Loader2 className="animate-spin" size={20} /> : <ArrowRight size={20} />}
      </button>
      {failed && <p role="alert" className="mt-3 text-sm text-rose-800">{t("public.signIn.failed")}</p>}
    </div>
  );
}

export function SignIn({ online, expired }: { online?: boolean; expired?: boolean }) {
  const t = useTranslations();
  const searchParams = useSearchParams();
  const callbackUrl = searchParams.get("callbackUrl") ??
    (typeof window !== "undefined" ? window.location.pathname + window.location.search : "/");
  return (
    <main className="grid min-h-dvh bg-white md:grid-cols-[48%_52%]">
      <section className="flex flex-col justify-between gap-12 px-7 py-8 sm:px-[8vw] md:px-[5vw] md:py-12 xl:px-[7vw]">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <Brand />
          <div className="flex items-center gap-2">
            <LanguagePicker compact />
            {expired && <AuthNav oidcEnabled />}
          </div>
        </div>
        <div className="max-w-md">
          <p className="mb-4 text-xs font-semibold uppercase tracking-[.18em] text-sky-700">{t("public.signIn.eyebrow")}</p>
          <h1 className="text-[clamp(2.35rem,4vw,4.25rem)] font-semibold leading-[1.08] tracking-[-0.055em] text-[var(--ink)]">
            {t("public.signIn.welcome")}<br />{t("public.app.name")}
          </h1>
          <p className="mt-5 max-w-sm text-base leading-7 text-slate-600">
            {t("public.signIn.subtitle")}
          </p>
          {expired && (
            <p role="alert" className="mt-4 text-sm text-amber-800">
              {t("public.signIn.sessionEnded")}
            </p>
          )}
          {searchParams.has("error") && <p role="alert" className="mt-4 text-sm text-rose-800">{t("public.signIn.incomplete")}</p>}
          <div className="mt-8"><SignInButton callbackUrl={callbackUrl} renew={Boolean(expired)} /></div>
          <p className="mt-4 flex items-center gap-2 text-sm text-slate-500">
            <ShieldCheck size={17} aria-hidden /> {t("public.signIn.sso")}
          </p>
        </div>
        <div className="text-xs text-slate-500">
          {online !== undefined && (
            <span className="inline-flex items-center gap-2">
              <span className={`h-2 w-2 rounded-full ${online ? "bg-emerald-500" : "bg-amber-500"}`} />
              {online ? t("public.signIn.apiOnline") : t("public.signIn.apiOffline")}
            </span>
          )}
        </div>
      </section>
      <div aria-hidden className="row-start-1 min-h-[27dvh] bg-[url('/reservoir.svg')] bg-cover bg-[center_47%] md:col-start-2 md:row-auto md:m-4 md:ml-0 md:rounded-3xl" />
    </main>
  );
}
