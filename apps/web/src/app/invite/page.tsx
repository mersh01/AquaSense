"use client";

import { LanguagePicker } from "@/components/layout/language-picker";
import { ErrorAlert, PageHeader, SuccessBanner } from "@/components/shared";
import {
  completeStaffInvite, previewStaffInvite, startStaffInvite, verifyStaffInvite,
} from "@/lib/api/public-onboarding";
import { useTranslations } from "next-intl";
import { useSearchParams } from "next/navigation";
import { Suspense, useState } from "react";

export default function StaffInvitePage() {
  const t = useTranslations();
  return (
    <Suspense fallback={<p className="p-6 text-sm">{t("public.registration.loading")}</p>}>
      <InviteAccept />
    </Suspense>
  );
}

function InviteAccept() {
  const t = useTranslations();
  const params = useSearchParams();
  const tenantId = params.get("tenantId") ?? "";
  const token = params.get("token") ?? "";
  const [phone, setPhone] = useState("");
  const [code, setCode] = useState("");
  const [password, setPassword] = useState("");
  const [email, setEmail] = useState("");
  const [preview, setPreview] = useState<{ inviteeName: string } | null>(null);
  const [challengeId, setChallengeId] = useState("");
  const [continuation, setContinuation] = useState("");
  const [error, setError] = useState("");
  const [done, setDone] = useState(false);
  const [busy, setBusy] = useState(false);

  async function run(action: () => Promise<void>) {
    setBusy(true);
    setError("");
    try {
      await action();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : t("public.registration.requestFailed"));
    } finally {
      setBusy(false);
    }
  }

  return (
    <main className="mx-auto max-w-lg space-y-4 p-6">
      <div className="flex justify-end"><LanguagePicker compact /></div>
      <PageHeader title={t("public.registration.inviteTitle")} description={t("public.registration.inviteDescription")} />
      <SuccessBanner message={done ? t("public.registration.inviteAccepted") : null} />
      <ErrorAlert message={error} />
      {!tenantId || !token ? <ErrorAlert message={t("public.registration.inviteIncomplete")} /> : null}
      {tenantId && token && !preview && (
        <button className="control" disabled={busy} onClick={() => void run(async () => {
          setPreview(await previewStaffInvite(tenantId, token));
        })}>{t("public.registration.openInvite")}</button>
      )}
      {preview && !challengeId && !done && (
        <form className="panel space-y-3 text-sm" onSubmit={(event) => {
          event.preventDefault();
          void run(async () => {
            const started = await startStaffInvite(tenantId, token, phone);
            setChallengeId(started.challengeId);
          });
        }}>
          <p>{t("public.registration.welcome", { name: preview.inviteeName })}</p>
          <label className="block">{t("public.registration.phone")}
            <input className="control mt-1 w-full" value={phone} onChange={(event) => setPhone(event.target.value)} required />
          </label>
          <button className="control" disabled={busy}>{t("public.registration.sendCode")}</button>
        </form>
      )}
      {challengeId && !continuation && !done && (
        <form className="panel space-y-3 text-sm" onSubmit={(event) => {
          event.preventDefault();
          void run(async () => {
            const verified = await verifyStaffInvite(tenantId, challengeId, phone, code);
            setContinuation(verified.continuation);
          });
        }}>
          <label className="block">{t("public.registration.smsCode")}
            <input className="control mt-1 w-full" value={code} onChange={(event) => setCode(event.target.value)} required />
          </label>
          <button className="control" disabled={busy}>{t("public.registration.verifyPhone")}</button>
        </form>
      )}
      {continuation && !done && (
        <form className="panel space-y-3 text-sm" onSubmit={(event) => {
          event.preventDefault();
          void run(async () => {
            await completeStaffInvite(tenantId, continuation, password, email);
            setDone(true);
          });
        }}>
          <label className="block">{t("public.registration.emailOptional")}
            <input className="control mt-1 w-full" type="email" value={email} onChange={(event) => setEmail(event.target.value)} />
          </label>
          <label className="block">{t("public.registration.password")}
            <input className="control mt-1 w-full" type="password" minLength={8} value={password}
              onChange={(event) => setPassword(event.target.value)} required />
          </label>
          <button className="control" disabled={busy}>{t("public.registration.finish")}</button>
        </form>
      )}
    </main>
  );
}
