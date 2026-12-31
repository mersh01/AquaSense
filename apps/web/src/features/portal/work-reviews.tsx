import { DataTable, ErrorAlert, StatusBadge, SuccessBanner } from "@/components/shared";
import {
  decidePortalWorkReview,
  listPortalWorkReviews,
  type PortalWorkReview,
} from "@/lib/api/portal";
import { formatDateTime } from "@/lib/utils";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";

export function PortalWorkReviews({ tenantId }: { tenantId: string }) {
  const client = useQueryClient();
  const [page, setPage] = useState(0);
  const [rejectId, setRejectId] = useState<string | null>(null);
  const [rejectReason, setRejectReason] = useState("");
  const list = useQuery({
    queryKey: ["portal", tenantId, "work-reviews", page],
    queryFn: () => listPortalWorkReviews(tenantId, page, 10),
  });
  const decide = useMutation({
    mutationFn: ({ id, approve, reason }: { id: string; approve: boolean; reason?: string }) =>
      decidePortalWorkReview(tenantId, id, { approve, reason }),
    onSuccess: () => {
      setRejectId(null);
      setRejectReason("");
      return client.invalidateQueries({ queryKey: ["portal", tenantId, "work-reviews"] });
    },
  });
  const total = list.data?.totalElements ?? 0;
  return (
    <section className="panel space-y-4">
      <h2 className="text-lg font-semibold">Work pending your approval</h2>
      <p className="text-sm text-slate-600">
        Review meter work and parts recorded by technicians before your utility finalizes the job.
      </p>
      {list.error ? <ErrorAlert message={list.error.message} onRetry={() => void list.refetch()} /> : null}
      {decide.error ? <ErrorAlert message={decide.error.message} /> : null}
      {decide.isSuccess ? <SuccessBanner message="Your decision was recorded." /> : null}
      <DataTable<PortalWorkReview>
        data={list.data?.content ?? []}
        loading={list.isPending}
        columns={[
          { accessorKey: "submittedAt", header: "Submitted", cell: ({ row }) => formatDateTime(row.original.submittedAt) },
          { accessorKey: "issueType", header: "Work type" },
          { accessorKey: "status", header: "Status", cell: ({ row }) => <StatusBadge status={row.original.status} /> },
          {
            id: "details",
            header: "Details",
            cell: ({ row }) => {
              const r = row.original;
              const partsSummary = r.partsUsed.length
                ? r.partsUsed
                    .map((p) => {
                      const label =
                        p.inventoryItemName?.trim() ||
                        p.inventoryItemCode?.trim() ||
                        p.inventoryItemId;
                      return `${label} × ${p.quantity}`;
                    })
                    .join(", ")
                : null;
              const bits = [
                r.serialNumber && `Meter ${r.serialNumber}`,
                r.reading != null && `Reading ${r.reading}`,
                partsSummary,
              ].filter(Boolean);
              return (
                <div className="max-w-md space-y-0.5 text-sm">
                  <div>{bits.join(" · ") || r.notes || "—"}</div>
                  {r.partsUsed.length ? (
                    <ul className="list-inside list-disc text-slate-600">
                      {r.partsUsed.map((p) => (
                        <li key={`${p.inventoryItemId}-${p.quantity}`}>
                          {p.inventoryItemName?.trim() || p.inventoryItemCode?.trim() || p.inventoryItemId}
                          {p.inventoryItemCode && p.inventoryItemName ? ` (${p.inventoryItemCode})` : ""}
                          {" · "}
                          {p.quantity}
                          {p.notes ? ` — ${p.notes}` : ""}
                        </li>
                      ))}
                    </ul>
                  ) : null}
                </div>
              );
            },
          },
          {
            id: "actions",
            header: "",
            cell: ({ row }) =>
              row.original.status === "PENDING_REVIEW" ? (
                <div className="flex flex-wrap gap-2">
                  <button
                    type="button"
                    className="text-sky-800 hover:underline"
                    disabled={decide.isPending}
                    onClick={() => decide.mutate({ id: row.original.id, approve: true })}
                  >
                    Approve
                  </button>
                  <button
                    type="button"
                    className="text-slate-700 hover:underline"
                    disabled={decide.isPending}
                    onClick={() => setRejectId(row.original.id)}
                  >
                    Reject
                  </button>
                </div>
              ) : null,
          },
        ]}
        pageSize={10}
        searchable={false}
        serverPage={{
          index: page,
          count: Math.ceil(total / 10),
          total,
          onChange: setPage,
        }}
      />
      {rejectId ? (
        <form
          className="space-y-2 rounded-md border border-slate-200 p-3"
          onSubmit={(event) => {
            event.preventDefault();
            decide.mutate({ id: rejectId, approve: false, reason: rejectReason });
          }}
        >
          <label className="block text-sm">
            Rejection reason
            <textarea
              className="control mt-1 w-full"
              required
              value={rejectReason}
              onChange={(e) => setRejectReason(e.target.value)}
            />
          </label>
          <div className="flex gap-2">
            <button className="control primary" type="submit" disabled={decide.isPending}>
              Submit rejection
            </button>
            <button className="control" type="button" onClick={() => setRejectId(null)}>
              Cancel
            </button>
          </div>
        </form>
      ) : null}
    </section>
  );
}