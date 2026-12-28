"use client";

import { ErrorAlert, PageHeader, SuccessBanner } from "@/components/shared";
import {
  completeStaffInvite, previewStaffInvite, startStaffInvite, verifyStaffInvite,
} from "@/lib/api/public-onboarding";
import { useSearchParams } from "next/navigation";
import { Suspense, useState } from "react";

export default function StaffInvitePage() {
  return (
    <Suspense fallback={<p className="p-6 text-sm">Loading invitation…</p>}>
      <InviteAccept />
    </Suspense>
  );
}

function InviteAccept() {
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
      setError(cause instanceof Error ? cause.message : "Request could not be completed");
    } finally {
      setBusy(false);
    }
  }

  return (
    <main className="mx-auto max-w-lg space-y-4 p-6">
      <PageHeader title="Accept staff invitation" description="Confirm your phone, then choose a password to join the utility." />
      <SuccessBanner message={done ? "Invitation accepted. Sign in with your phone number and password." : null} />
      <ErrorAlert message={error} />
      {!tenantId || !token ? <ErrorAlert message="This invitation link is incomplete." /> : null}
      {tenantId && token && !preview && (
        <button className="control" disabled={busy} onClick={() => void run(async () => {
          setPreview(await previewStaffInvite(tenantId, token));
        })}>Open invitation</button>
      )}
      {preview && !challengeId && !done && (
        <form className="panel space-y-3 text-sm" onSubmit={(event) => {
          event.preventDefault();
          void run(async () => {
            const started = await startStaffInvite(tenantId, token, phone);
            setChallengeId(started.challengeId);
          });
        }}>
          <p>Welcome, {preview.inviteeName}.</p>
          <label className="block">Phone
            <input className="control mt-1 w-full" value={phone} onChange={(event) => setPhone(event.target.value)} required />
          </label>
          <button className="control" disabled={busy}>Send verification code</button>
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
          <label className="block">SMS code
            <input className="control mt-1 w-full" value={code} onChange={(event) => setCode(event.target.value)} required />
          </label>
          <button className="control" disabled={busy}>Verify phone</button>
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
          <label className="block">Email (optional)
            <input className="control mt-1 w-full" type="email" value={email} onChange={(event) => setEmail(event.target.value)} />
          </label>
          <label className="block">Password
            <input className="control mt-1 w-full" type="password" minLength={8} value={password}
              onChange={(event) => setPassword(event.target.value)} required />
          </label>
          <button className="control" disabled={busy}>Finish setup</button>
        </form>
      )}
    </main>
  );
}
