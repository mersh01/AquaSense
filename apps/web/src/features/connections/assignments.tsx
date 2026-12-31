"use client";

import { AuditTimeline, DynamicForm, EmptyState, ErrorAlert, LoadingState, SuccessBanner } from "@/components/shared";
import {
  assignConnectionServiceArea, listOrganizationAssignmentHistory, listServiceAreaAssignmentHistory,
  transferConnectionOrganization, type ServiceConnection,
} from "@/lib/api/connections";
import { listServiceBoundaries } from "@/lib/api/gis";
import { listOrganizationUnits } from "@/lib/api/organization";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { z } from "zod";

const organizationSchema = z.object({
  targetOrganizationUnitId: z.string().min(1, "Select an organization unit"),
  transferDate: z.iso.date("Select an effective date"),
  transferReason: z.string().trim().max(500),
});
const boundarySchema = z.object({
  serviceBoundaryId: z.string().min(1, "Select a service boundary"),
  assignmentDate: z.iso.date("Select an effective date"),
  assignmentReason: z.string().trim().max(500),
});

export function Assignments({ tenantId, connection, readUnits, readBoundaries }: {
  tenantId: string; connection: ServiceConnection; readUnits: boolean; readBoundaries: boolean;
}) {
  const client = useQueryClient();
  const { id, organizationUnitId } = connection;
  const units = useQuery({
    queryKey: ["organization-units", tenantId],
    queryFn: () => listOrganizationUnits(tenantId),
    enabled: readUnits,
  });
  const [boundarySearch, setBoundarySearch] = useState("");
  const boundaries = useQuery({
    queryKey: ["connection-boundaries", tenantId, organizationUnitId, boundarySearch],
    queryFn: () => listServiceBoundaries(tenantId, { organizationUnitId, size: 50, q: boundarySearch }),
    enabled: readBoundaries,
  });
  const orgHistory = useQuery({
    queryKey: ["connections", tenantId, "org-history", id],
    queryFn: () => listOrganizationAssignmentHistory(tenantId, id),
  });
  const areaHistory = useQuery({
    queryKey: ["connections", tenantId, "area-history", id],
    queryFn: () => listServiceAreaAssignmentHistory(tenantId, id),
  });
  const change = useMutation({
    mutationFn: (input: z.infer<typeof organizationSchema> | z.infer<typeof boundarySchema>) =>
      "transferDate" in input
        ? transferConnectionOrganization(tenantId, id, {
          targetOrganizationUnitId: input.targetOrganizationUnitId,
          effectiveFrom: `${input.transferDate}T00:00:00Z`, reason: input.transferReason || undefined,
        })
        : assignConnectionServiceArea(tenantId, id, {
          serviceBoundaryId: input.serviceBoundaryId,
          effectiveFrom: `${input.assignmentDate}T00:00:00Z`, reason: input.assignmentReason || undefined,
        }),
    onSuccess: () => client.invalidateQueries({ queryKey: ["connections", tenantId] }),
  });
  return (
    <section className="panel space-y-4">
      <h2 className="font-semibold">Organization &amp; service area</h2>
      <SuccessBanner message={change.isSuccess ? "Assignment updated." : null} />
      <ErrorAlert message={change.error?.message} />
      <div className="grid gap-4 lg:grid-cols-2">
        <div className="space-y-3">
          <ErrorAlert message={units.error?.message} onRetry={() => void units.refetch()} />
          {readUnits && units.data && <DynamicForm schema={organizationSchema} busy={change.isPending}
            onSubmit={(values) => change.mutate(values)} submitLabel="Transfer org unit" fields={[
              { name: "targetOrganizationUnitId", label: "Transfer to org unit", type: "select", colSpan: 2,
                options: units.data.map((unit) => ({ value: unit.id, label: `${unit.code} — ${unit.name}`, disabled: unit.id === organizationUnitId })) },
              { name: "transferDate", label: "Transfer date (UTC)", type: "date" },
              { name: "transferReason", label: "Transfer reason", type: "text" },
            ]} />}
          <h3 className="text-sm font-medium">Organization assignment history</h3>
          <ErrorAlert message={orgHistory.error?.message} onRetry={() => void orgHistory.refetch()} />
          {orgHistory.isLoading && <LoadingState />}
          {orgHistory.data && <AuditTimeline events={orgHistory.data.map((period) => ({
            id: period.id, timestamp: period.effectiveFrom, title: period.organizationUnitName ?? period.organizationUnitId,
            detail: [period.effectiveUntil ? `Until ${period.effectiveUntil}` : "Open", period.assignmentReason].filter(Boolean).join(" · "),
          }))} />}
        </div>
        <div className="space-y-3">
          <ErrorAlert message={boundaries.error?.message} onRetry={() => void boundaries.refetch()} />
          {readBoundaries && boundaries.data && (boundaries.data.content.length || boundarySearch ?
            <DynamicForm schema={boundarySchema} busy={change.isPending} submitLabel="Assign service area"
              onSubmit={(values) => change.mutate(values)} fields={[
                { name: "serviceBoundaryId", label: "Service boundary", type: "searchable-select", colSpan: 2,
                  placeholder: "Select a service boundary",
                  onSearch: setBoundarySearch, loading: boundaries.isFetching, error: boundaries.error?.message,
                  emptyMessage: "No service boundaries match",
                  options: boundaries.data.content.map((area) => ({ value: area.id, label: area.name })) },
                { name: "assignmentDate", label: "Assignment date (UTC)", type: "date" },
                { name: "assignmentReason", label: "Assignment reason", type: "text" },
              ]} />
            : <EmptyState title="No service boundaries for this unit" description="Manage service boundaries in GIS." />)}
          <h3 className="text-sm font-medium">Service area history</h3>
          <ErrorAlert message={areaHistory.error?.message} onRetry={() => void areaHistory.refetch()} />
          {areaHistory.isLoading && <LoadingState />}
          {areaHistory.data && <AuditTimeline events={areaHistory.data.map((period) => ({
            id: period.id, timestamp: period.effectiveFrom, title: period.serviceBoundaryName ?? period.serviceBoundaryId ?? "None",
            detail: [period.effectiveUntil ? `Until ${period.effectiveUntil}` : "Open", period.assignmentReason].filter(Boolean).join(" · "),
          }))} />}
        </div>
      </div>
    </section>
  );
}
