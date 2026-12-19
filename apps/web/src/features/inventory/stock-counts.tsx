import {
  ApprovalDialog, DataTable, DynamicForm, ErrorAlert, LoadingState, StatusBadge, SuccessBanner,
} from "@/components/shared";
import {
  approveStockCountLine, createStockCountSession, currentReviewerId, getStockCountSession,
  listStockCountSessions, rejectStockCountLine, submitStockCountSession, upsertStockCountLine, type StockCountSession,
} from "@/lib/api/inventory";
import { formatDateTime } from "@/lib/utils";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import type { CellContext } from "@tanstack/react-table";
import { useCallback, useState } from "react";
import { z } from "zod";
import type { StockChoices } from "./stock-operations";
import { stockQuantity } from "./stock-quantity";

type CountProps = StockChoices & { manage: boolean; approve: boolean; filter: string };
const startSchema = z.object({ countLocation: z.string().min(1, "Choose a location.") });
const lineSchema = z.object({
  countItem: z.string().min(1, "Choose an item."),
  countedQuantity: stockQuantity,
});

export function StockCounts(props: CountProps) {
  const { tenantId, locations, manage } = props;
  const client = useQueryClient();
  const [page, setPage] = useState(0);
  const [session, setSession] = useState("");
  const sessions = useQuery({
    queryKey: ["inventory", tenantId, "counts", page],
    queryFn: () => listStockCountSessions(tenantId, page),
  });
  const start = useMutation({
    mutationFn: (location: string) => createStockCountSession(tenantId, location),
    onSuccess: (created) => {
      setPage(0);
      setSession(created.id);
      return client.invalidateQueries({ queryKey: ["inventory", tenantId, "counts"] });
    },
  });
  const total = sessions.data?.totalElements ?? 0;
  // Keep the button mounted when item and location options finish loading during a click.
  const viewCount = useCallback(({ row }: CellContext<StockCountSession, unknown>) => (
    <button className="control" disabled={start.isPending} onClick={() => setSession(row.original.id)}>View count</button>
  ), [start.isPending]);
  return (
    <section className="panel space-y-4">
      <h2 className="font-semibold">Stock counts</h2>
      {session ? (
        <CountSession key={session} {...props} id={session} close={() => setSession("")} />
      ) : (
        <>
          {manage && locations.length > 0 && (
            <DynamicForm schema={startSchema} busy={start.isPending} error={start.error?.message} submitLabel="Start count session"
              onSubmit={({ countLocation }) => start.mutate(countLocation)} fields={[
                { name: "countLocation", type: "select", label: "Count location",
                  options: locations.map((s) => ({ value: s.id, label: `${s.code} · ${s.name}` })) },
              ]} />
          )}
          {sessions.error ? <ErrorAlert message={sessions.error.message} onRetry={() => void sessions.refetch()} /> : (
            <DataTable data={sessions.data?.content ?? []} loading={sessions.isPending} searchable={false}
              serverPage={{ index: page, total, count: Math.ceil(total / 10), onChange: setPage }}
              emptyMessage="No stock counts." columns={[
                { accessorKey: "createdAt", header: "Started", cell: ({ row }) => formatDateTime(row.original.createdAt) },
                { accessorKey: "stockLocationId", header: "Location", cell: ({ row }) =>
                  locations.find((loc) => loc.id === row.original.stockLocationId)?.name ?? row.original.stockLocationId },
                { accessorKey: "status", header: "Status", cell: ({ row }) => <StatusBadge status={row.original.status} /> },
                { id: "view", header: "Session", cell: viewCount },
              ]} />
          )}
        </>
      )}
    </section>
  );
}

function CountSession({ tenantId, id, approve, manage, items, filter, close }: CountProps & {
  id: string; close: () => void;
}) {
  const client = useQueryClient();
  const [decision, setDecision] = useState<{ line: string; action: "approve" | "reject" } | null>(null);
  const detail = useQuery({
    queryKey: ["inventory", tenantId, "count", id],
    queryFn: () => getStockCountSession(tenantId, id),
  });
  const submitted = detail.data?.session.status === "SUBMITTED";
  const matched = Boolean(detail.data?.lines.length) && detail.data?.lines.every((line) => line.lineStatus === "NO_VARIANCE");
  const pending = submitted && detail.data?.lines.some((line) => line.lineStatus === "PENDING");
  const reviewer = useQuery({
    queryKey: ["stock-reviewer", tenantId], queryFn: currentReviewerId, enabled: approve && pending,
  });
  const save = useMutation({
    mutationFn: async (action: () => Promise<unknown>) => { await action(); },
    onSuccess: async () => {
      await client.invalidateQueries({ queryKey: ["inventory", tenantId] });
      setDecision(null);
    },
  });
  const line = detail.data?.lines.find((l) => l.id === decision?.line && l.lineStatus === "PENDING");
  const canReview = approve && pending && reviewer.isSuccess && Boolean(reviewer.data)
    && detail.data?.session.createdBy !== reviewer.data;
  const edit = manage && detail.data?.session.status === "OPEN";
  return (
    <div className="space-y-4">
      <button className="control" disabled={save.isPending} onClick={close}>Back to counts</button>
      {detail.error ? <ErrorAlert message={detail.error.message} onRetry={() => void detail.refetch()} />
        : !detail.data ? <LoadingState /> : (
          <>
            <p className="break-all text-sm">Session {id} · <StatusBadge status={detail.data.session.status} /></p>
            {pending && <p className="text-sm">Only another authorized user can review the creator’s variances.</p>}
            {submitted && matched && <p className="text-sm">This earlier count has no recorded variance. Verify the original quantities before closing it.</p>}
            {approve && pending && <ErrorAlert message={reviewer.error?.message} onRetry={() => void reviewer.refetch()} />}
            {!decision && <ErrorAlert message={save.error?.message} />}
            <SuccessBanner message={save.isSuccess ? "Stock count updated." : null} />
            {edit && (
              <DynamicForm key={filter} schema={lineSchema} busy={save.isPending} submitLabel="Save line"
                onSubmit={({ countItem, countedQuantity }) => save.mutate(() => upsertStockCountLine(tenantId, id, countItem, countedQuantity))}
                fields={[
                  { name: "countItem", label: "Count item", type: "select", options: items.filter((i) => !i.tracksSerial)
                    .map((i) => ({ value: i.id, label: `${i.itemCode} · ${i.name}` })) },
                  { name: "countedQuantity", label: "Counted quantity", type: "text" },
                ]} />
            )}
            <DataTable data={detail.data.lines} searchPlaceholder="Filter count lines" columns={[
              { accessorKey: "inventoryItemId", header: "Item", cell: ({ row }) =>
                items.find((i) => i.id === row.original.inventoryItemId)?.itemCode ?? row.original.inventoryItemId },
              { accessorKey: "systemQuantityOnHand", header: "On hand" },
              { accessorKey: "countedQuantity", header: "Counted" },
              { accessorKey: "varianceQuantity", header: "Variance" },
              { accessorKey: "lineStatus", header: "Review", cell: ({ row }) => (
                <div className="flex items-center gap-2">
                  <StatusBadge status={row.original.lineStatus} />
                  {canReview && row.original.lineStatus === "PENDING" && (
                    <>
                      <button className="control" disabled={save.isPending} onClick={() => setDecision({ line: row.original.id, action: "approve" })}>Approve</button>
                      <button className="control" disabled={save.isPending} onClick={() => setDecision({ line: row.original.id, action: "reject" })}>Reject</button>
                    </>
                  )}
                </div>
              ) },
            ]} />
            {(edit || (manage && submitted && matched)) && (
              <button className="control" disabled={save.isPending || !detail.data.lines.length}
                onClick={() => save.mutate(() => submitStockCountSession(tenantId, id))}>
                {matched ? "Close matched count" : "Submit for approval"}
              </button>
            )}
            {canReview && decision && line && (
              <ApprovalDialog open title="Review stock variance" actionType={decision.action}
                description={`Item ${line.inventoryItemId}: counted ${line.countedQuantity}, variance ${line.varianceQuantity}. Approval posts a stock adjustment.`}
                busy={save.isPending} error={save.error?.message}
                onCancel={() => { setDecision(null); save.reset(); }}
                onConfirm={(reason) => save.mutate(() => decision.action === "approve"
                  ? approveStockCountLine(tenantId, id, line.id)
                  : rejectStockCountLine(tenantId, id, line.id, reason!))} />
            )}
          </>
        )}
    </div>
  );
}
