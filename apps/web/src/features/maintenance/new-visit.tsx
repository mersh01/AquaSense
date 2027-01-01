"use client";

import { DetailDrawer, DynamicForm, ErrorAlert, SearchableSelect, SuccessBanner } from "@/components/shared";
import { listConnections } from "@/lib/api/connections";
import { createMaintenanceRequest, createPreventiveSchedule } from "@/lib/api/maintenance";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useTranslations } from "next-intl";
import { useState } from "react";
import { z } from "zod";
import { MAINTENANCE_ISSUE_TYPES } from "./issue-types";

const requestSchema = z.object({
  issueType: z.enum(MAINTENANCE_ISSUE_TYPES.map((entry) => entry.value) as [string, ...string[]]),
  priority: z.enum(["LOW", "NORMAL", "HIGH", "URGENT"]),
  description: z.string().trim().min(1).max(4000),
});
const scheduleSchema = z.object({
  title: z.string().trim().min(1).max(200), intervalDays: z.number().int().positive(), firstDueAt: z.string(),
});

export function NewVisit({ tenantId, kind }: { tenantId: string; kind: "request" | "schedule" }) {
  const t = useTranslations();
  const [open, setOpen] = useState(false);
  const [search, setSearch] = useState("");
  const [connection, setConnection] = useState<string | null>(null);
  const [selected, setSelected] = useState<{ value: string; label: string; description?: string } | null>(null);
  const client = useQueryClient();
  const connections = useQuery({
    queryKey: ["maintenance-connections", tenantId, search],
    queryFn: () => listConnections(tenantId, 0, 50, { q: search }),
    enabled: open,
  });
  const save = useMutation({
    mutationFn: async (values: z.infer<typeof requestSchema> | z.infer<typeof scheduleSchema>) => {
      if (!connection) throw new Error(t("maintenance.chooseConnection"));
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
  const title = kind === "request" ? t("maintenance.newRequest") : t("maintenance.newSchedule");
  return (
    <>
      <button className="control" onClick={() => { save.reset(); setSearch(""); setConnection(null); setSelected(null); setOpen(true); }}>{title}</button>
      <SuccessBanner message={save.isSuccess ? t("maintenance.createdKind", { kind }) : null} />
      <DetailDrawer open={open} title={title} onClose={() => { if (!save.isPending) setOpen(false); }}>
        <div className="space-y-4">
          <SearchableSelect value={connection} disabled={save.isPending}
            placeholder={t("maintenance.chooseServiceConnection")} searchPlaceholder={t("maintenance.searchConnections")}
            onSearch={setSearch} loading={connections.isFetching} error={connections.error?.message}
            selectedOption={selected} emptyMessage={t("maintenance.noConnectionsMatch")}
            onChange={(id) => {
              setConnection(id);
              setSelected(id ? (connections.data?.content ?? [])
                .filter((c) => c.id === id)
                .map((c) => ({ value: c.id, label: c.connectionNumber, description: c.serviceAddress ?? undefined }))[0] ?? selected : null);
            }}
            options={(connections.data?.content ?? []).map((c) => ({
              value: c.id, label: c.connectionNumber, description: c.serviceAddress ?? undefined,
            }))} />
          <ErrorAlert message={save.error?.message} />
          {kind === "request" ? (
            <DynamicForm schema={requestSchema} defaultValues={{ issueType: "LEAK", priority: "NORMAL" }}
              submitLabel={t("maintenance.createRequest")} busy={save.isPending} onSubmit={(v) => save.mutate(v)}
              fields={[
                { name: "issueType", type: "select", label: t("maintenance.issueType"),
                  options: MAINTENANCE_ISSUE_TYPES.map((entry) => ({ value: entry.value, label: t(entry.labelKey) })) },
                { name: "priority", type: "select", label: t("common.priority"),
                  options: [
                    { value: "LOW", label: t("support.priorityLow") }, { value: "NORMAL", label: t("support.priorityNormal") },
                    { value: "HIGH", label: t("support.priorityHigh") }, { value: "URGENT", label: t("support.priorityUrgent") },
                  ] },
                { name: "description", type: "textarea", label: t("common.description"), colSpan: 2 },
              ]} />
          ) : (
            <DynamicForm schema={scheduleSchema} defaultValues={{ intervalDays: 30 }}
              submitLabel={t("maintenance.createSchedule")} busy={save.isPending} onSubmit={(v) => save.mutate(v)}
              fields={[
                { name: "title", type: "text", label: t("common.title"), colSpan: 2 },
                { name: "intervalDays", type: "number", min: 1, label: t("maintenance.intervalDays") },
                { name: "firstDueAt", type: "datetime", label: t("maintenance.firstDueLocal") },
              ]} />
          )}
        </div>
      </DetailDrawer>
    </>
  );
}
