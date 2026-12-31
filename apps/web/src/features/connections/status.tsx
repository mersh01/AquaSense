"use client";

import { ApprovalDialog, AuditTimeline, ErrorAlert, LoadingState, SuccessBanner } from "@/components/shared";
import {
  approveConnectionStatusChangeRequest, fetchConnectionStatusHistory, listPendingConnectionStatusChangeRequests,
  rejectConnectionStatusChangeRequest, type ConnectionStatusChangeRequest,
} from "@/lib/api/connections";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import { useState } from "react";

export function StatusHistory({ tenantId, connectionId }: { tenantId: string; connectionId: string }) {
  const history = useQuery({
    queryKey: ["connections", tenantId, "history", connectionId],
    queryFn: () => fetchConnectionStatusHistory(tenantId, connectionId),
  });
  return (
    <section className="panel space-y-3">
      <h2 className="font-semibold">Status history</h2>
      <ErrorAlert message={history.error?.message} onRetry={() => void history.refetch()} />
      {history.isLoading && <LoadingState />}
      {history.data && <AuditTimeline events={history.data.map((entry) => ({
        id: entry.id, timestamp: entry.changedAt, title: `${entry.fromStatus ?? "INIT"} → ${entry.toStatus}`,
        status: entry.toStatus, detail: entry.notes,
      }))} />}
    </section>
  );
}

export function PendingChanges({ tenantId }: { tenantId: string }) {
  const client = useQueryClient();
  const [decision, setDecision] = useState<{ request: ConnectionStatusChangeRequest; action: "approve" | "reject" } | null>(null);
  const pending = useQuery({
    queryKey: ["connections", tenantId, "pending"],
    queryFn: () => listPendingConnectionStatusChangeRequests(tenantId),
  });
  const review = useMutation({
    mutationFn: ({ request, action, reason }: NonNullable<typeof decision> & { reason?: string }) => {
      if (action === "approve") return approveConnectionStatusChangeRequest(tenantId, request.connectionId, request.id);
      if (!reason || reason.length > 500) throw new Error("Provide a reason of up to 500 characters.");
      return rejectConnectionStatusChangeRequest(tenantId, request.connectionId, request.id, reason);
    },
    onSuccess: () => {
      setDecision(null);
      return client.invalidateQueries({ queryKey: ["connections", tenantId] });
    },
  });
  return (
    <>
      <ErrorAlert message={pending.error?.message} onRetry={() => void pending.refetch()} />
      <SuccessBanner message={review.data && `Status change: ${review.data.status}.`} />
      {pending.data?.length ? <section className="panel space-y-2">
        <h2 className="font-semibold">Pending connection status changes</h2>
        {pending.data.map((request) => (
          <div key={request.id} className="flex flex-wrap items-center gap-3 text-sm">
            <Link href={`/admin/connections/${request.connectionId}`} className="text-sky-800 hover:underline">{request.connectionNumber ?? request.connectionId}</Link>
            <span>{request.fromStatus} → {request.toStatus}</span>
            <span>{request.notes}</span>
            <button className="text-emerald-800 hover:underline" disabled={review.isPending}
              onClick={() => { review.reset(); setDecision({ request, action: "approve" }); }}>Approve</button>
            <button className="text-rose-800 hover:underline" disabled={review.isPending}
              onClick={() => { review.reset(); setDecision({ request, action: "reject" }); }}>Reject</button>
          </div>
        ))}
      </section> : null}
      {decision && <ApprovalDialog open actionType={decision.action} title="Review connection status change"
        description={`${decision.request.connectionNumber ?? decision.request.connectionId}: ${decision.request.fromStatus} → ${decision.request.toStatus}`}
        error={review.error?.message} busy={review.isPending} onCancel={() => setDecision(null)}
        onConfirm={(reason) => review.mutate({ ...decision, reason })} />}
    </>
  );
}
