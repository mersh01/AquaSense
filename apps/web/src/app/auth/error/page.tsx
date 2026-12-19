"use client";

import { Brand } from "@/components/layout/brand";
import { SignInButton } from "@/components/layout/sign-in";
import Link from "next/link";
import { useSearchParams } from "next/navigation";

const MESSAGES: Record<string, string> = {
  Configuration: "Sign-in is temporarily unavailable. Contact your administrator if this continues.",
  AccessDenied: "You do not have permission to sign in to AquaSense.",
  Verification: "The sign-in link is no longer valid. Start again from the home page.",
  OAuthSignInError: "Could not reach the sign-in service. Try again in a moment.",
  OAuthCallbackError: "The sign-in service could not complete your request. Please start again.",
  Default: "Sign-in failed. Try again or contact your administrator.",
};

export default function AuthErrorPage() {
  const searchParams = useSearchParams();
  const code = searchParams.get("error") ?? "Default";
  const message = Object.hasOwn(MESSAGES, code) ? MESSAGES[code] : MESSAGES.Default;

  return (
    <main className="mx-auto flex min-h-dvh max-w-lg flex-col gap-8 px-6 py-12">
      <Brand />
      <section className="rounded-xl border border-rose-200 bg-rose-50 px-5 py-4 text-sm text-rose-900">
        <h1 className="text-lg font-semibold text-[var(--ink)]">Sign-in error</h1>
        <p className="mt-2">{message}</p>
      </section>
      <div className="flex flex-wrap gap-3">
        <SignInButton label="Try sign-in again" />
        <Link href="/" className="rounded-xl border border-slate-200 px-5 py-3 font-semibold text-slate-700 hover:bg-slate-50">
          Home
        </Link>
      </div>
    </main>
  );
}