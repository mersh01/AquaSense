import {
  ApprovalDialog, DataTable, DetailDrawer, DynamicForm, ErrorAlert, LoadingState, StatusBadge, SuccessBanner,
} from "@/components/shared";
import {
  approveStockCountLine, createStockCountSession, currentReviewerId, getStockCountSession, invalidateInventoryQueries,
  listInventoryItems, listStockCountSessions, listStockLocations, rejectStockCountLine, submitStockCountSession, upsertStockCountLine, type StockCountSession,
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
  const [starting, setStarting] = useState(false);
  const [locationSearch, setLocationSearch] = useState("");
  const locationQuery = useQuery({
    queryKey: ["inventory-options", tenantId, "count-locations", locationSearch],
    queryFn: () => listStockLocations(tenantId, 0, 50, locationSearch),
    enabled: manage,
  });
  const locationRows = locationQuery.data?.content.filter((location) => location.status === "ACTIVE") ?? locations;
  const sessions = useQuery({
    queryKey: ["inventory", tenantId, "counts", page],
    queryFn: () => listStockCountSessions(tenantId, page),
  });
  const start = useMutation({
    mutationFn: (location: string) => createStockCountSession(tenantId, location),
    onSuccess: async (created) => {
      setPage(0);
      setStarting(false);
      setSession(created.id);
      await invalidateInventoryQueries(client, tenantId);
    },
  });
  const total = sessions.data?.totalElements ?? 0;
  // Keep the button mounted when item and location options finish loading during a click.
  const viewCount = useCallback(({ row }: CellContext<StockCountSession, unknown>) => (
    <button className="control" disabled={start.isPending} onClick={() => setSession(row.original.id)}>View count</button>
  ), [start.isPending]);
  return (
    <section className="panel space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="font-semibold">Stock counts</h2>
        {manage && !session && (
          <button className="control" type="button" onClick={() => { start.reset(); setStarting(true); }}>Start count</button>
        )}
      </div>
      {session ? (
        <CountSession key={session} {...props} id={session} close={() => setSession("")} />
      ) : (
        <>
          {starting && manage && (
            <DetailDrawer open title="Start count" onClose={() => { if (!start.isPending) setStarting(false); }}>
              {locationRows.length > 0 || locationSearch ? (
                <DynamicForm schema={startSchema} busy={start.isPending} error={start.error?.message} submitLabel="Start count"
                  onSubmit={({ countLocation }) => start.mutate(countLocation)} fields={[
                    { name: "countLocation", type: "searchable-select", label: "Count location",
                      placeholder: "Choose a location", onSearch: setLocationSearch, loading: locationQuery.isFetching,
                      emptyMessage: "No locations match",
                      options: locationRows.map((s) => ({ value: s.id, label: `${s.code} · ${s.name}` })) },
                  ]} />
              ) : <p className="text-sm text-slate-600">No locations available.</p>}
            </DetailDrawer>
          )}
          {sessions.error ? <ErrorAlert message={sessions.error.message} onRetry={() => void sessions.refetch()} /> : (
            <DataTable data={sessions.data?.content ?? []} loading={sessions.isPending} searchable={false}
              serverPage={{ index: page, total, count: Math.ceil(total / 10), onChange: setPage }}
              emptyMessage="No stock counts." columns={[
                { accessorKey: "createdAt", header: "Started", cell: ({ row }) => formatDateTime(row.original.createdAt) },
                { accessorKey: "stockLocationId", header: "Location", cell: ({ row }) =>
                  row.original.stockLocationName
                    ?? locations.find((loc) => loc.id === row.original.stockLocationId)?.name
                    ?? "Location" },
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
  const [itemSearch, setItemSearch] = useState(filter);
  const itemQuery = useQuery({
    queryKey: ["inventory-options", tenantId, "count-items", itemSearch],
    queryFn: () => listInventoryItems(tenantId, 0, 50, itemSearch),
    enabled: manage,
  });
  const itemRows = itemQuery.data?.content.filter((item) => item.status === "ACTIVE") ?? items;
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
      await invalidateInventoryQueries(client, tenantId);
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
            <p className="text-sm"><StatusBadge status={detail.data.session.status} /></p>
            {approve && pending && <ErrorAlert message={reviewer.error?.message} onRetry={() => void reviewer.refetch()} />}
            {!decision && <ErrorAlert message={save.error?.message} />}
            <SuccessBanner message={save.isSuccess ? "Stock count updated." : null} />
            {edit && (
              <DynamicForm key={filter} schema={lineSchema} busy={save.isPending} submitLabel="Save line"
                onSubmit={({ countItem, countedQuantity }) => save.mutate(() => upsertStockCountLine(tenantId, id, countItem, countedQuantity))}
                fields={[
                  { name: "countItem", label: "Count item", type: "searchable-select", placeholder: "Choose an item",
                    onSearch: setItemSearch, loading: itemQuery.isFetching, emptyMessage: "No items match",
                    options: itemRows.filter((i) => !i.tracksSerial)
                    .map((i) => ({ value: i.id, label: `${i.itemCode} · ${i.name}` })) },
                  { name: "countedQuantity", label: "Counted quantity", type: "text" },
                ]} />
            )}
            <DataTable data={detail.data.lines} searchPlaceholder="Filter count lines" columns={[
              { accessorKey: "inventoryItemId", header: "Item", cell: ({ row }) =>
                row.original.itemCode
                  ?? items.find((i) => i.id === row.original.inventoryItemId)?.itemCode
                  ?? row.original.inventoryItemId },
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
                description={`Item ${line.itemCode ?? line.itemName ?? line.inventoryItemId}: counted ${line.countedQuantity}, variance ${line.varianceQuantity}. Approval posts a stock adjustment.`}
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
