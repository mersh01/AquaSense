import {
  DetailDrawer, DynamicForm, ErrorAlert, LoadingState, StatusBadge, type DynamicFieldConfig,
} from "@/components/shared";
import {
  getPlatformTenantWorkload, updatePlatformTenantQuotas,
  type PlatformTenant, type TenantWorkloadLimits,
} from "@/lib/api/platform-tenants";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { z } from "zod";

// DynamicForm uses valueAsNumber: an intentionally empty number input becomes NaN, not zero.
const limit = z.union([z.number().int().min(0).max(2147483647), z.nan().transform(() => null)]).nullable();
const quotaSchema = z.object({
  maxCustomers: limit,
  maxServiceConnections: limit,
  maxDevices: limit,
  maxTenantMemberships: limit,
});
const resources = [
  ["customers", "maxCustomers", "Customers"],
  ["serviceConnections", "maxServiceConnections", "Service connections"],
  ["devices", "maxDevices", "Devices"],
  ["tenantMemberships", "maxTenantMemberships", "Memberships"],
] as const;
const quotaFields: DynamicFieldConfig<keyof TenantWorkloadLimits>[] = resources.map(([, name, label]) => ({
  name, label: `Max ${label.toLowerCase()}`, type: "number", min: 0, max: 2147483647,
  step: "1", placeholder: "Unlimited",
}));

export function QuotaDrawer({ tenant, onClose, onSaved }: {
  tenant: PlatformTenant;
  onClose: () => void;
  onSaved: (message: string) => void;
}) {
  const client = useQueryClient();
  const queryKey = ["platform-workload", tenant.id];
  const workload = useQuery({
    queryKey, queryFn: () => getPlatformTenantWorkload(tenant.id), retry: false,
    refetchOnWindowFocus: false,
  });
  const save = useMutation({
    mutationFn: (values: TenantWorkloadLimits) => updatePlatformTenantQuotas(tenant.id, values),
    onSuccess: () => {
      // The PATCH returns limits only. Recompute resource health on the next drawer open.
      client.removeQueries({ queryKey });
      for (const key of ["tenant-settings", "tenant-workload"]) {
        void client.invalidateQueries({ queryKey: [key, tenant.id] });
      }
      onSaved(`Saved quotas for ${tenant.name}.`);
    },
  });
  const snapshot = workload.data;
  return (
    <DetailDrawer open title={`Workload quotas — ${tenant.name}`} subtitle={tenant.code}
      onClose={() => !save.isPending && onClose()}>
      {workload.isError ? (
        <ErrorAlert message={workload.error.message} onRetry={() => void workload.refetch()} />
      ) : !snapshot || workload.isFetching ? (
        <LoadingState label="Loading usage…" />
      ) : (
        <div className="space-y-5">
          <dl className="divide-y divide-slate-100 text-sm">
            {resources.map(([key, field, label]) => {
              const status = snapshot.resources.find((row) => row.resource === key)?.status;
              return (
                <div key={key} className="flex flex-wrap justify-between gap-2 py-2">
                  <dt>{label}</dt>
                  <dd className="flex items-center gap-2">
                    {snapshot.usage[key]} / {snapshot.limits[field] ?? "Unlimited"}
                    <StatusBadge status={status} tone={status === "AT_LIMIT" ? "rose" : status === "NEAR_LIMIT" ? "amber" : "emerald"} />
                  </dd>
                </div>
              );
            })}
          </dl>
          <p className="text-sm text-slate-600">Leave a limit blank for unlimited. Zero prevents new records.</p>
          <DynamicForm<TenantWorkloadLimits> schema={quotaSchema} fields={quotaFields}
            defaultValues={snapshot.limits} submitLabel="Save quotas" busy={save.isPending}
            error={save.error?.message} onSubmit={(values) => save.mutate(values)} />
        </div>
      )}
    </DetailDrawer>
  );
}
