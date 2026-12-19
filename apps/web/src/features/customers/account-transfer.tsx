"use client";

import { AuditTimeline, ConfirmationDialog, ErrorAlert, LoadingState, SuccessBanner } from "@/components/shared";
import { listAccountOwnershipHistory, listCustomers, transferAccountOwnership, type CustomerAccount } from "@/lib/api/customers";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { z } from "zod";

const transferSchema = z.object({
  targetCustomerId: z.guid("Enter a valid target customer ID"),
  effectiveFrom: z.iso.date("Select an effective date"),
  reason: z.string().trim().max(2000),
});

export function AccountTransfer({ tenantId, customerId, accounts }: {
  tenantId: string; customerId: string; accounts: CustomerAccount[];
}) {
  const client = useQueryClient();
  const [selected, setSelected] = useState("");
  const account = accounts.find((item) => item.id === selected) ?? accounts[0];
  const [search, setSearch] = useState("");
  const [target, setTarget] = useState("");
  const [error, setError] = useState("");
  const [pending, setPending] = useState<(z.infer<typeof transferSchema> & { accountId: string }) | null>(null);
  const matches = useQuery({
    queryKey: ["customers", tenantId, "targets", search],
    queryFn: () => listCustomers(tenantId, 0, 10, search),
    enabled: Boolean(search),
  });
  const history = useQuery({
    queryKey: ["ownership", tenantId, account?.id],
    queryFn: () => listAccountOwnershipHistory(tenantId, account.id),
    enabled: Boolean(account),
  });
  const transfer = useMutation({
    mutationFn: ({ accountId, effectiveFrom, ...input }: NonNullable<typeof pending>) =>
      transferAccountOwnership(tenantId, customerId, accountId, { ...input, effectiveFrom: `${effectiveFrom}T00:00:00Z` }),
    onSuccess: async (_, input) => {
      setPending(null);
      setTarget("");
      setSearch("");
      await Promise.all([
        client.invalidateQueries({ queryKey: ["accounts", tenantId] }),
        client.invalidateQueries({ queryKey: ["ownership", tenantId, input.accountId] }),
        client.invalidateQueries({ queryKey: ["connections", tenantId] }),
        client.invalidateQueries({ queryKey: ["customers", tenantId] }),
      ]);
    },
  });
  if (!account && !transfer.isSuccess) return null;
  const inputClass = "mt-1 block w-full rounded-md border px-3 py-2";
  return (
    <section className="space-y-3 rounded-lg border bg-white p-4 text-sm">
      <SuccessBanner message={transfer.isSuccess ? "Account ownership transferred." : null} />
      {account && <>
        <h2 className="text-base font-semibold">Account ownership transfer</h2>
        <p>Linked connections move with the account. Issued invoices keep their original customer references.</p>
        <label className="block">Account
          <select className={inputClass} value={account.id} onChange={(event) => {
            setSelected(event.target.value);
            setTarget("");
            setSearch("");
            setError("");
          }}>
            {accounts.map((item) => <option key={item.id} value={item.id}>{item.accountNumber} ({item.status})</option>)}
          </select>
        </label>
        <form className="flex items-end gap-2" onSubmit={(event) => {
          event.preventDefault();
          setSearch(String(new FormData(event.currentTarget).get("search")).trim());
          setTarget("");
        }}>
          <label>Search target customer<input name="search" className={inputClass} placeholder="Name or number" required /></label>
          <button className="rounded-md border px-3 py-2">Search</button>
        </form>
        <ErrorAlert message={matches.error?.message} />
        {matches.isLoading && <LoadingState />}
        {matches.data?.content.filter((hit) => hit.id !== customerId).map((hit) => (
          <button type="button" key={hit.id} className="block text-sky-800 hover:underline"
            onClick={() => { setTarget(hit.id); setSearch(""); }}>
            {hit.fullName} ({hit.customerNumber}) · {hit.id}
          </button>
        ))}
        <form key={account.id} className="grid items-end gap-3 sm:grid-cols-2" onSubmit={(event) => {
          event.preventDefault();
          const parsed = transferSchema.safeParse(Object.fromEntries(new FormData(event.currentTarget)));
          if (!parsed.success) return setError(parsed.error.issues[0].message);
          if (parsed.data.targetCustomerId === customerId) return setError("Choose a different customer.");
          setError("");
          transfer.reset();
          setPending({ ...parsed.data, accountId: account.id });
        }}>
          <label>Target customer ID<input className={inputClass} name="targetCustomerId" value={target} onChange={(event) => setTarget(event.target.value.trim())} required /></label>
          <label>Effective from (UTC date)<input className={inputClass} type="date" name="effectiveFrom" required /></label>
          <label>Reason<input className={inputClass} name="reason" maxLength={2000} /></label>
          <button disabled={transfer.isPending} className="rounded-md bg-sky-700 px-3 py-2 text-white">Transfer ownership</button>
        </form>
        <ErrorAlert message={error} />
        {pending && pending.accountId === account.id && <ConfirmationDialog open
          title="Transfer account ownership?" confirmLabel="Confirm transfer" busy={transfer.isPending}
          description={`Transfer ${account.accountNumber} and linked connections to ${pending.targetCustomerId} effective ${pending.effectiveFrom} UTC?`}
          error={transfer.error?.message} onCancel={() => setPending(null)} onConfirm={() => transfer.mutate(pending)} />}
        <h3 className="font-medium">Ownership history (selected account)</h3>
        <ErrorAlert message={history.error?.message} onRetry={() => void history.refetch()} />
        {history.isLoading && <LoadingState />}
        {history.data && <AuditTimeline events={history.data.map((period) => ({
          id: period.id, timestamp: period.effectiveFrom, title: `Customer ${period.customerId}`,
          detail: [period.effectiveUntil ? `Until ${period.effectiveUntil}` : "Open", period.transferReason].filter(Boolean).join(" · "),
        }))} />}
      </>}
    </section>
  );
}
