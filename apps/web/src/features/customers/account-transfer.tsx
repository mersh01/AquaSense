"use client";

import { AuditTimeline, ConfirmationDialog, CustomerSelect, ErrorAlert, LoadingState, SuccessBanner } from "@/components/shared";
import { getCustomer, listAccountOwnershipHistory, transferAccountOwnership, type CustomerAccount } from "@/lib/api/customers";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { z } from "zod";

const transferSchema = z.object({
  targetCustomerId: z.guid("Select a target customer"),
  effectiveFrom: z.iso.date("Select an effective date"),
  reason: z.string().trim().max(2000),
});

export function AccountTransfer({ tenantId, customerId, accounts }: {
  tenantId: string; customerId: string; accounts: CustomerAccount[];
}) {
  const client = useQueryClient();
  const [selected, setSelected] = useState("");
  const account = accounts.find((item) => item.id === selected) ?? accounts[0];
  const [target, setTarget] = useState("");
  const [error, setError] = useState("");
  const [pending, setPending] = useState<(z.infer<typeof transferSchema> & { accountId: string }) | null>(null);
  const history = useQuery({
    queryKey: ["ownership", tenantId, account?.id],
    queryFn: () => listAccountOwnershipHistory(tenantId, account.id),
    enabled: Boolean(account),
  });
  const historyCustomerIds = [...new Set((history.data ?? []).map((period) => period.customerId))];
  const historyCustomers = useQuery({
    queryKey: ["customers", tenantId, "ownership-labels", historyCustomerIds],
    queryFn: async () => {
      const rows = await Promise.all(historyCustomerIds.map((id) => getCustomer(tenantId, id).catch(() => null)));
      return new Map(rows.filter((row) => row != null).map((row) => [row.id, `${row.customerNumber} — ${row.fullName}`]));
    },
    enabled: historyCustomerIds.length > 0,
  });
  const transfer = useMutation({
    mutationFn: ({ accountId, effectiveFrom, ...input }: NonNullable<typeof pending>) =>
      transferAccountOwnership(tenantId, customerId, accountId, { ...input, effectiveFrom: `${effectiveFrom}T00:00:00Z` }),
    onSuccess: async (_, input) => {
      setPending(null);
      setTarget("");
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
            setError("");
          }}>
            {accounts.map((item) => <option key={item.id} value={item.id}>{item.accountNumber} ({item.status})</option>)}
          </select>
        </label>
        <CustomerSelect tenantId={tenantId} value={target} excludeId={customerId} label="Target customer"
          onChange={setTarget} />
        <form key={account.id} className="grid items-end gap-3 sm:grid-cols-2" onSubmit={(event) => {
          event.preventDefault();
          const parsed = transferSchema.safeParse({
            ...Object.fromEntries(new FormData(event.currentTarget)),
            targetCustomerId: target,
          });
          if (!parsed.success) return setError(parsed.error.issues[0].message);
          if (parsed.data.targetCustomerId === customerId) return setError("Choose a different customer.");
          setError("");
          transfer.reset();
          setPending({ ...parsed.data, accountId: account.id });
        }}>
          <label>Effective from (UTC date)<input className={inputClass} type="date" name="effectiveFrom" required /></label>
          <label>Reason<input className={inputClass} name="reason" maxLength={2000} /></label>
          <button disabled={transfer.isPending} className="rounded-md bg-sky-700 px-3 py-2 text-white">Transfer ownership</button>
        </form>
        <ErrorAlert message={error} />
        {pending && pending.accountId === account.id && <ConfirmationDialog open
          title="Transfer account ownership?" confirmLabel="Confirm transfer" busy={transfer.isPending}
          description={`Transfer ${account.accountNumber} and linked connections to the selected customer effective ${pending.effectiveFrom} UTC?`}
          error={transfer.error?.message} onCancel={() => setPending(null)} onConfirm={() => transfer.mutate(pending)} />}
        <h3 className="font-medium">Ownership history (selected account)</h3>
        <ErrorAlert message={history.error?.message} onRetry={() => void history.refetch()} />
        {history.isLoading && <LoadingState />}
        {history.data && <AuditTimeline events={history.data.map((period) => ({
          id: period.id, timestamp: period.effectiveFrom, title: historyCustomers.data?.get(period.customerId) ?? "Customer",
          detail: [period.effectiveUntil ? `Until ${period.effectiveUntil}` : "Open", period.transferReason].filter(Boolean).join(" · "),
        }))} />}
      </>}
    </section>
  );
}
