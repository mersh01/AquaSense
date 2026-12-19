import { ApprovalDialog, ConfirmationDialog } from "@/components/shared";
import {
  activatePlatformTenant, approveTenantLifecycleRequest, exportPlatformTenant,
  rejectTenantLifecycleRequest, setNationalReportingParticipant, suspendPlatformTenant,
  type PlatformTenant, type TenantLifecycleRequest,
} from "@/lib/api/platform-tenants";
import { useMutation, useQueryClient } from "@tanstack/react-query";

export type TenantAction =
  | { type: "suspend" | "activate"; tenant: PlatformTenant; approval: boolean }
  | { type: "reporting"; tenant: PlatformTenant }
  | { type: "export"; tenant: PlatformTenant }
  | { type: "approve" | "reject"; tenant: PlatformTenant; request: TenantLifecycleRequest };

async function download(tenant: PlatformTenant) {
  const blob = await exportPlatformTenant(tenant.id);
  const url = URL.createObjectURL(blob);
  try {
    const link = document.createElement("a");
    link.href = url;
    link.download = `aquasense-tenant-${tenant.code}-export.json`;
    link.click();
  } finally {
    URL.revokeObjectURL(url);
  }
}

export function TenantActionDialog({ action, onClose, onSaved, onUpdated }: {
  action: TenantAction;
  onClose: () => void;
  onSaved: (message: string) => void;
  onUpdated: (tenant: PlatformTenant) => void;
}) {
  const client = useQueryClient();
  const { tenant, type } = action;
  const utility = `${tenant.name} (${tenant.code})`;
  const mutation = useMutation({
    mutationFn: async () => {
      switch (type) {
        case "approve":
          return (await approveTenantLifecycleRequest(action.request.id)).tenant;
        case "reject":
          await rejectTenantLifecycleRequest(action.request.id);
          return;
        case "reporting":
          return setNationalReportingParticipant(tenant.id, !tenant.nationalReportingParticipant);
        case "export":
          await download(tenant);
          return;
        case "activate":
          return activatePlatformTenant(tenant.id);
        case "suspend":
          return suspendPlatformTenant(tenant.id);
      }
    },
    onSuccess: (updated) => {
      if ("request" in action) {
        client.setQueryData<TenantLifecycleRequest[]>(["platform-pending"], (pending) =>
          pending?.filter((row) => row.id !== action.request.id));
      }
      if (type === "export") return onSaved(`Started export download for ${utility}.`);
      if (type === "reject") return onSaved(`Rejected ${action.request.action} for ${utility}.`);
      if (!updated) return;
      if ("approval" in action && updated.status === tenant.status) {
        void client.invalidateQueries({ queryKey: ["platform-pending"] });
        return onSaved(`Requested ${type} for ${utility}. Awaiting a different operator’s approval.`);
      }
      onUpdated(updated);
      if (type !== "reporting") void client.invalidateQueries({ queryKey: ["my-tenants"] });
      onSaved(type === "reporting" ? `Updated national reporting for ${utility}.` : `${utility} is now ${updated.status}.`);
    },
  });
  const props = {
    open: true, onCancel: onClose, busy: mutation.isPending, error: mutation.error?.message,
    onConfirm: () => mutation.mutate(),
  };
  if ("request" in action) {
    const description = `${action.request.action} for ${utility}, requested by ${action.request.requestedByPrincipal}. Only a different operator can decide this request.`;
    // The reject endpoint accepts no reason; do not prompt for a note that would be discarded.
    return type === "approve"
      ? <ApprovalDialog {...props} title="Approve lifecycle request?" description={description} />
      : <ConfirmationDialog {...props} title="Reject lifecycle request?" description={description} destructive confirmLabel="Reject" />;
  }
  if (type === "export") {
    return <ConfirmationDialog {...props} title="Export utility data?" confirmLabel="Export JSON"
      description={`Download the audited JSON export for ${utility}. It contains sensitive utility data.`} />;
  }
  if (type === "reporting") {
    const label = tenant.nationalReportingParticipant ? "Opt out" : "Opt in";
    return <ConfirmationDialog {...props} title="Change national reporting?" confirmLabel={label}
      description={`${utility} will be ${tenant.nationalReportingParticipant ? "excluded from" : "included in"} national aggregates.`} />;
  }
  const label = type === "activate" ? "Activate" : "Suspend";
  return <ConfirmationDialog {...props} title={`${label} ${utility}?`} destructive={type === "suspend"}
    confirmLabel={action.approval ? "Submit request" : label}
    description={action.approval ? "A different platform operator must approve this change." : "This change takes effect immediately."} />;
}
