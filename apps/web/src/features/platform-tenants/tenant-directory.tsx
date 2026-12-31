import {
  DataTable, EmptyState, ErrorAlert, LoadingState, StatusBadge, SuccessBanner,
} from "@/components/shared";
import { ApiError } from "@/lib/api/http";
import {
  fetchPlatformPublicInfo, listPendingTenantLifecycleRequests, listPlatformTenants,
  type PlatformTenant, type TenantLifecycleRequest,
} from "@/lib/api/platform-tenants";
import { getNationalIndicatorsAsPlatformOperator } from "@/lib/api/reports";
import { formatDateTime } from "@/lib/utils";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import type { ColumnDef } from "@tanstack/react-table";
import Link from "next/link";
import { useState } from "react";
import { QuotaDrawer } from "./quota-drawer";
import { TenantActionDialog, type TenantAction } from "./tenant-actions";
import { CreateTenantDrawer, EditTenantDrawer, MembershipDrawer, OperatorDrawer, RevokeMembershipDrawer } from "./tenant-forms";

type Operation = TenantAction
  | { type: "create" }
  | { type: "operator" }
  | { type: "grant"; tenant: PlatformTenant }
  | { type: "revoke"; tenant: PlatformTenant }
  | { type: "edit"; tenant: PlatformTenant }
  | { type: "quotas"; tenant: PlatformTenant };

export function TenantDirectory() {
  const list = useQuery({ queryKey: ["platform-tenants"], queryFn: listPlatformTenants, retry: false });
  if (list.isError) {
    if (list.error instanceof ApiError && [401, 403].includes(list.error.status)) {
      return <EmptyState title="Platform operator access required" description="Sign in with an authorized account." />;
    }
    return <ErrorAlert message="Could not load utilities." onRetry={() => void list.refetch()} />;
  }
  if (!list.data) return <LoadingState label="Loading utilities…" />;
  return <DirectoryContent tenants={list.data} />;
}

function DirectoryContent({ tenants }: { tenants: PlatformTenant[] }) {
  const [operation, setOperation] = useState<Operation | null>(null);
  const [notice, setNotice] = useState("");
  const client = useQueryClient();
  const policy = useQuery({ queryKey: ["platform-info"], queryFn: fetchPlatformPublicInfo, retry: false });
  const pending = useQuery({
    queryKey: ["platform-pending"], queryFn: listPendingTenantLifecycleRequests, retry: false,
  });
  if (policy.isPending || pending.isPending) return <LoadingState label="Loading lifecycle controls…" />;
  const approval = policy.data?.tenantLifecycleRequiresApproval;
  const byId = new Map(tenants.map((tenant) => [tenant.id, tenant]));
  const pendingIds = new Set(pending.data?.map((row) => row.tenantId));

  function open(next: Operation) {
    setNotice("");
    setOperation(next);
  }
  function close() {
    setOperation(null);
  }
  function saved(message: string) {
    close();
    setNotice(message);
  }
  function updateTenant(updated: PlatformTenant) {
    client.setQueryData<PlatformTenant[]>(["platform-tenants"], (rows) =>
      [...(rows ?? []).filter((row) => row.id !== updated.id), updated].sort((a, b) => a.name.localeCompare(b.name)));
    void client.invalidateQueries({ queryKey: ["platform-national"] });
    void client.invalidateQueries({ queryKey: ["national-indicators"] });
  }
  const columns: ColumnDef<PlatformTenant>[] = [
    { accessorKey: "name", header: "Utility" },
    { accessorKey: "code", header: "Code" },
    { accessorKey: "status", header: "Status", cell: ({ row }) => <StatusBadge status={row.original.status} /> },
    {
      id: "reporting", header: "National reporting",
      accessorFn: (tenant) => tenant.nationalReportingParticipant ? "Participating" : "Opted out",
    },
    {
      id: "actions", header: "Actions",
      cell: ({ row: { original: tenant } }) => {
        const active = tenant.status === "ACTIVE";
        const waiting = pendingIds.has(tenant.id);
        return (
          <div className="flex min-w-52 flex-wrap gap-1.5">
            <button className="control min-h-8 text-xs" disabled={!policy.isSuccess || typeof approval !== "boolean" || !pending.isSuccess ||
              waiting || (approval && !active && tenant.status !== "SUSPENDED")}
              onClick={() => open({ type: active ? "suspend" : "activate", tenant, approval: Boolean(approval) })}>
              {waiting ? "Pending review" : active ? "Suspend" : "Activate"}
            </button>
            <button className="control min-h-8 text-xs" onClick={() => open({ type: "reporting", tenant })}>
              {tenant.nationalReportingParticipant ? "Opt out of national" : "Opt in to national"}
            </button>
            <button className="control min-h-8 text-xs" onClick={() => open({ type: "export", tenant })}>Export JSON</button>
            <button className="control min-h-8 text-xs" onClick={() => open({ type: "quotas", tenant })}>Quotas</button>
            <button className="control min-h-8 text-xs" onClick={() => open({ type: "edit", tenant })}>Edit</button>
            <button className="control min-h-8 text-xs" onClick={() => open({ type: "grant", tenant })}>Create admin</button>
            <button className="control min-h-8 text-xs" onClick={() => open({ type: "revoke", tenant })}>Revoke access</button>
          </div>
        );
      },
    },
  ];
  const requestColumns: ColumnDef<TenantLifecycleRequest>[] = [
    { id: "name", header: "Utility", accessorFn: (row) => byId.get(row.tenantId)?.name ?? "Unavailable utility" },
    { accessorKey: "action", header: "Action" },
    { accessorKey: "requestedByPrincipal", header: "Requested by" },
    { accessorKey: "createdAt", header: "Requested", cell: ({ row }) => formatDateTime(row.original.createdAt) },
    {
      id: "review", header: "Review", cell: ({ row: { original: request } }) => {
        const tenant = byId.get(request.tenantId);
        return tenant && <div className="flex gap-2">
          <button className="control" onClick={() => open({ type: "approve", request, tenant })}>Approve</button>
          <button className="control text-rose-700" onClick={() => open({ type: "reject", request, tenant })}>Reject</button>
        </div>;
      },
    },
  ];
  return (
    <>
      <SuccessBanner message={notice} />
      {policy.isError ? <ErrorAlert message="Could not load lifecycle policy." onRetry={() => void policy.refetch()} />
        : approval && <p className="text-sm text-slate-600">Activations and suspensions require approval by a different operator.</p>}
      {pending.isError ? <ErrorAlert message="Could not load pending approvals." onRetry={() => void pending.refetch()} />
        : pending.data?.length ? (
          <section className="space-y-3">
            <h2 className="font-semibold">Pending lifecycle approvals</h2>
            <DataTable data={pending.data} columns={requestColumns} searchPlaceholder="Search pending requests…" />
          </section>
        ) : null}
      <DataTable data={tenants} columns={columns} searchPlaceholder="Search utilities, codes or status…"
        emptyMessage="No matching utilities." toolbarExtra={<>
          <button className="control" disabled={pending.isFetching || policy.isFetching}
            onClick={() => {
              for (const key of ["platform-tenants", "platform-info", "platform-pending"]) {
                void client.invalidateQueries({ queryKey: [key] });
              }
            }}>Refresh</button>
          <button className="control" onClick={() => open({ type: "operator" })}>Add operator</button>
          <button className="control bg-sky-700 text-white hover:text-white" onClick={() => open({ type: "create" })}>New tenant</button>
        </>} />
      <NationalPreview />
      {operation?.type === "create" ? (
        <CreateTenantDrawer onClose={close} onCreated={(tenant) => {
          updateTenant(tenant);
          saved(`Created ${tenant.name}.`);
        }} />
      ) : operation?.type === "quotas" ? (
        <QuotaDrawer tenant={operation.tenant} onClose={close} onSaved={saved} />
      ) : operation?.type === "edit" ? (
        <EditTenantDrawer tenant={operation.tenant} onClose={close} onSaved={(tenant) => {
          updateTenant(tenant);
          saved(`Updated ${tenant.name}.`);
        }} />
      ) : operation?.type === "operator" ? (
        <OperatorDrawer onClose={close} onSaved={saved} />
      ) : operation?.type === "grant" ? (
        <MembershipDrawer tenant={operation.tenant} onClose={close} onSaved={saved} />
      ) : operation?.type === "revoke" ? (
        <RevokeMembershipDrawer tenant={operation.tenant} onClose={close} onSaved={saved} />
      ) : operation && (
        <TenantActionDialog action={operation} onClose={close} onSaved={saved} onUpdated={updateTenant} />
      )}
    </>
  );
}

function NationalPreview() {
  const [open, setOpen] = useState(false);
  const report = useQuery({
    queryKey: ["platform-national"], queryFn: getNationalIndicatorsAsPlatformOperator,
    enabled: open, retry: false,
  });
  return (
    <section className="panel space-y-3 text-sm">
      <button className="font-medium text-sky-800" aria-expanded={open} onClick={() => setOpen(!open)}>
        {open ? "Hide" : "Show"} national aggregate preview
      </button>
      {open && (report.isError ? <ErrorAlert message="Could not load national indicators." onRetry={() => void report.refetch()} />
        : !report.data ? <LoadingState /> : (
          <p>{report.data.participatingTenantCount} participating utilities · Outstanding billed:{" "}
            {report.data.totals.outstandingBilledAmount} {report.data.currencyCode}. {report.data.currencyNote}{" "}
            <Link className="text-sky-700 underline" href="/admin/national-reports">Tenant-scoped national reports</Link>
          </p>
        ))}
    </section>
  );
}
