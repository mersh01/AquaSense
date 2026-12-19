import { DetailDrawer, DynamicForm, ErrorAlert, SearchableSelect, SuccessBanner } from "@/components/shared";
import { listConnections } from "@/lib/api/connections";
import { createMaintenanceRequest, createPreventiveSchedule } from "@/lib/api/maintenance";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { z } from "zod";

const requestSchema = z.object({
  issueType: z.string().trim().min(1).max(100), priority: z.enum(["LOW", "NORMAL", "HIGH", "URGENT"]),
  description: z.string().trim().min(1).max(4000),
});
const scheduleSchema = z.object({
  title: z.string().trim().min(1).max(200), intervalDays: z.number().int().positive(), firstDueAt: z.string(),
});

export function NewVisit({ tenantId, kind }: { tenantId: string; kind: "request" | "schedule" }) {
  const [open, setOpen] = useState(false);
  const [page, setPage] = useState(0);
  const [connection, setConnection] = useState<string | null>(null);
  const client = useQueryClient();
  const connections = useQuery({
    queryKey: ["maintenance-connections", tenantId, page],
    queryFn: () => listConnections(tenantId, page, 50),
    enabled: open,
  });
  const save = useMutation({
    mutationFn: async (values: z.infer<typeof requestSchema> | z.infer<typeof scheduleSchema>) => {
      if (!connection) throw new Error("Choose a service connection.");
      if ("issueType" in values) {
        await createMaintenanceRequest(tenantId, { ...values, serviceConnectionId: connection });
      } else {
        await createPreventiveSchedule(tenantId, {
          ...values, serviceConnectionId: connection,
          firstDueAt: (values.firstDueAt ? new Date(values.firstDueAt) : new Date()).toISOString(),
        });
      }
    },
    onSuccess: async () => {
      await client.invalidateQueries({ queryKey: ["maintenance", tenantId] });
      setOpen(false);
    },
  });
  const title = kind === "request" ? "New maintenance request" : "New preventive schedule";
  function changePage(next: number) {
    setConnection(null);
    setPage(next);
  }
  return (
    <>
      <button className="control" onClick={() => { save.reset(); changePage(0); setOpen(true); }}>{title}</button>
      <SuccessBanner message={save.isSuccess ? `Created ${kind}.` : null} />
      <DetailDrawer open={open} title={title} onClose={() => { if (!save.isPending) setOpen(false); }}>
        <div className="space-y-4">
          <ErrorAlert message={connections.error?.message} onRetry={() => void connections.refetch()} />
          <SearchableSelect key={page} value={connection} onChange={setConnection} disabled={save.isPending || connections.isPending}
            placeholder={connections.isPending ? "Loading connections…" : "Choose service connection"}
            options={(connections.data?.content ?? []).map((c) => ({
              value: c.id, label: c.connectionNumber, description: c.serviceAddress ?? undefined,
            }))} />
          {(connections.data?.totalPages ?? 0) > 1 && (
            <div className="flex items-center justify-between text-sm">
              <button className="control" disabled={!page || save.isPending} onClick={() => changePage(page - 1)}>Previous</button>
              Connections {page + 1} / {connections.data?.totalPages}
              <button className="control" disabled={page + 1 >= (connections.data?.totalPages ?? 0) || save.isPending}
                onClick={() => changePage(page + 1)}>Next</button>
            </div>
          )}
          <ErrorAlert message={save.error?.message} />
          {kind === "request" ? (
            <DynamicForm schema={requestSchema} defaultValues={{ issueType: "LEAK", priority: "NORMAL" }}
              submitLabel="Create request" busy={save.isPending} onSubmit={(v) => save.mutate(v)}
              fields={[
                { name: "issueType", type: "text", label: "Issue type" },
                { name: "priority", type: "select", label: "Priority",
                  options: requestSchema.shape.priority.options.map((value) => ({ value, label: value })) },
                { name: "description", type: "textarea", label: "Description", colSpan: 2 },
              ]} />
          ) : (
            <DynamicForm schema={scheduleSchema} defaultValues={{ intervalDays: 30 }}
              submitLabel="Create schedule" busy={save.isPending} onSubmit={(v) => save.mutate(v)}
              fields={[
                { name: "title", type: "text", label: "Title", colSpan: 2 },
                { name: "intervalDays", type: "number", min: 1, label: "Interval (days)" },
                { name: "firstDueAt", type: "datetime", label: "First due (local)", description: "Leave blank to start now." },
              ]} />
          )}
        </div>
      </DetailDrawer>
    </>
  );
}
