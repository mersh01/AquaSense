"use client";

import { Brand } from "@/components/layout/brand";
import { SignInButton } from "@/components/layout/sign-in";
import { useTranslations } from "next-intl";
import Link from "next/link";
import { useSearchParams } from "next/navigation";

const MESSAGE_KEYS: Record<string, string> = {
  Configuration: "public.signIn.errorConfiguration",
  AccessDenied: "public.signIn.errorAccessDenied",
  Verification: "public.signIn.errorVerification",
  OAuthSignInError: "public.signIn.errorOauthSignIn",
  OAuthCallbackError: "public.signIn.errorOauthCallback",
  Default: "public.signIn.errorDefault",
};

export default function AuthErrorPage() {
  const t = useTranslations();
  const searchParams = useSearchParams();
  const code = searchParams.get("error") ?? "Default";
  const message = t(Object.hasOwn(MESSAGE_KEYS, code) ? MESSAGE_KEYS[code] : MESSAGE_KEYS.Default);

  return (
    <main className="mx-auto flex min-h-dvh max-w-lg flex-col gap-8 px-6 py-12">
      <Brand />
      <section className="rounded-xl border border-rose-200 bg-rose-50 px-5 py-4 text-sm text-rose-900">
        <h1 className="text-lg font-semibold text-[var(--ink)]">{t("public.signIn.errorTitle")}</h1>
        <p className="mt-2">{message}</p>
      </section>
      <div className="flex flex-wrap gap-3">
        <SignInButton label={t("public.signIn.tryAgain")} />
        <Link href="/" className="rounded-xl border border-slate-200 px-5 py-3 font-semibold text-slate-700 hover:bg-slate-50">
          {t("public.signIn.home")}
        </Link>
      </div>
    </main>
  );
}
