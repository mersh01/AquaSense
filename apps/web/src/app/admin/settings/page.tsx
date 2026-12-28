"use client";

import {
  DynamicForm, ErrorAlert, LoadingState, PageHeader, SuccessBanner, type DynamicFieldConfig,
} from "@/components/shared";
import { TenantAccess } from "@/components/shared/tenant-access";
import { TenantAccessSummary } from "@/components/shared/tenant-access-summary";
import { getTenantSettings, patchTenantSettings, type TenantSettingsMap } from "@/lib/api/settings";
import { useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { z } from "zod";

const settingsSchema = z.object({
  billingNotificationsEnabled: z.boolean(),
  deviceOfflineThresholdHours: z.number().int().min(1).max(720),
  billingVatRatePercent: z.number().min(0).max(100),
  billingAdjustmentsRequireApproval: z.boolean(),
  connectionStatusChangesRequireApproval: z.boolean(),
  paymentRefundsRequireApproval: z.boolean(),
  supportResponseTargetHours: z.number().int().min(1).max(720),
  supportResolutionTargetHours: z.number().int().min(1).max(2160),
  highConsumptionThresholdM3: z.number().positive(),
  leakMinFlowM3PerHour: z.number().positive(),
  manualReadingsRequireApproval: z.boolean(),
  workloadQuotaNearLimitPercent: z.number().int().min(50).max(99),
  maxHierarchyDepth: z.number().int().min(1).max(20),
  customerSelfRegistrationEnabled: z.boolean(),
});
type Settings = z.infer<typeof settingsSchema>;

const fields: DynamicFieldConfig<keyof Settings>[] = [
  { name: "billingVatRatePercent", label: "Billing VAT Rate (%)", type: "number", step: "0.01", min: 0, max: 100 },
  { name: "deviceOfflineThresholdHours", label: "Device Offline Threshold (hours)", type: "number", min: 1, max: 720 },
  { name: "supportResponseTargetHours", label: "Support SLA Response Target (hours)", type: "number", min: 1, max: 720 },
  { name: "supportResolutionTargetHours", label: "Support SLA Resolution Target (hours)", type: "number", min: 1, max: 2160 },
  { name: "highConsumptionThresholdM3", label: "High Consumption Alert Threshold (m³)", type: "number", step: "any" },
  { name: "leakMinFlowM3PerHour", label: "Leak Detection Flow Threshold (m³/h)", type: "number", step: "any" },
  { name: "maxHierarchyDepth", label: "Max Organization Hierarchy Depth", type: "number", min: 1, max: 20 },
  { name: "workloadQuotaNearLimitPercent", label: "Quota Warning Threshold (%)", type: "number", min: 50, max: 99 },
  { name: "billingNotificationsEnabled", label: "Enable Billing Notifications", type: "checkbox" },
  { name: "billingAdjustmentsRequireApproval", label: "Require Maker-Checker Approval for Invoice Adjustments", type: "checkbox" },
  { name: "paymentRefundsRequireApproval", label: "Require Maker-Checker Approval for Payment Refunds", type: "checkbox" },
  { name: "manualReadingsRequireApproval", label: "Require Approval for Manual Meter Readings", type: "checkbox" },
  { name: "connectionStatusChangesRequireApproval", label: "Require Approval for Connection Status Changes", type: "checkbox" },
  { name: "customerSelfRegistrationEnabled", label: "Allow customer self-registration", type: "checkbox" },
];

function settingsValues({ general = {}, organization = {} }: TenantSettingsMap): Settings {
  const flag = (key: string, fallback = false) => {
    const value = general[key] ?? fallback;
    return typeof value === "number" ? Math.trunc(value) !== 0 : String(value).trim().toLowerCase() === "true";
  };
  return {
    billingNotificationsEnabled: flag("billingNotificationsEnabled", true),
    deviceOfflineThresholdHours: Number(general.deviceOfflineThresholdHours ?? 72),
    billingVatRatePercent: Number(general.billingVatRatePercent ?? 0),
    billingAdjustmentsRequireApproval: flag("billingAdjustmentsRequireApproval"),
    connectionStatusChangesRequireApproval: flag("connectionStatusChangesRequireApproval"),
    paymentRefundsRequireApproval: flag("paymentRefundsRequireApproval"),
    supportResponseTargetHours: Number(general.supportResponseTargetHours ?? 24),
    supportResolutionTargetHours: Number(general.supportResolutionTargetHours ?? 72),
    highConsumptionThresholdM3: Number(general.highConsumptionThresholdM3 ?? 50),
    leakMinFlowM3PerHour: Number(general.leakMinFlowM3PerHour ?? 0.5),
    manualReadingsRequireApproval: flag("manualReadingsRequireApproval"),
    workloadQuotaNearLimitPercent: Number(general.workloadQuotaNearLimitPercent ?? 80),
    maxHierarchyDepth: Number(organization.maxHierarchyDepth ?? 10),
    customerSelfRegistrationEnabled: flag("customerSelfRegistrationEnabled"),
  };
}

export default function TenantSettingsPage() {
  return (
    <div className="space-y-5">
      <PageHeader title="Tenant Settings" description="Configure billing, approvals, telemetry thresholds and service targets for the active utility." />
      <TenantAccess>{(tenantId) => <TenantAccessSummary tenantId={tenantId} />}</TenantAccess>
      <TenantAccess permission={Permission.tenantSettingsRead}>
        {(tenantId) => <SettingsPanel tenantId={tenantId} />}
      </TenantAccess>
    </div>
  );
}

function SettingsPanel({ tenantId }: { tenantId: string }) {
  const { can, isFallback } = useTenantPermissions(tenantId);
  const manage = !isFallback && can(Permission.tenantSettingsManage);
  const client = useQueryClient();
  const queryKey = ["tenant-settings", tenantId];
  const query = useQuery({
    queryKey, queryFn: () => getTenantSettings(tenantId), retry: false, refetchOnWindowFocus: false,
  });
  const save = useMutation({
    mutationFn: (patch: TenantSettingsMap) => patchTenantSettings(tenantId, patch),
    onSuccess: (updated, patch) => {
      client.setQueryData(queryKey, updated);
      if (patch.general) {
        void client.invalidateQueries({ queryKey: ["tenant-workload", tenantId] });
        void client.invalidateQueries({ queryKey: ["platform-workload", tenantId] });
      }
    },
  });
  if (query.isError) return <ErrorAlert message="Could not load tenant settings." onRetry={() => void query.refetch()} />;
  if (!query.data || query.isFetching) return <LoadingState label="Loading tenant settings…" />;
  const { settings, generalReadOnly } = query.data;
  const visibleFields = generalReadOnly
    ? fields.map((field) => ({ ...field, disabled: field.name !== "maxHierarchyDepth" }))
    : fields;
  const defaults = settingsValues(settings);
  function submit(values: Settings) {
    if (!manage) return;
    // Send only edited fields so unrelated settings and concurrent changes are preserved.
    const patch: TenantSettingsMap = {};
    for (const { name, disabled } of visibleFields) {
      if (disabled || values[name] === defaults[name]) continue;
      const section = name === "maxHierarchyDepth" ? "organization" : "general";
      patch[section] ??= {};
      patch[section][name] = values[name];
    }
    if (Object.keys(patch).length) save.mutate(patch);
  }
  return (
    <div className="panel space-y-4" onChange={() => { if (save.isSuccess || save.isError) save.reset(); }}>
      <SuccessBanner message={save.isSuccess ? "Tenant settings saved." : null} />
      {manage && generalReadOnly && (
        <p className="text-sm text-amber-900">
          General settings are read-only because this utility has protected callback settings.
          You can still update the organization hierarchy depth.
        </p>
      )}
      <fieldset disabled={!manage} className="min-w-0">
        <DynamicForm key={query.dataUpdatedAt} schema={settingsSchema} fields={visibleFields} defaultValues={defaults}
          onSubmit={submit} busy={save.isPending} error={save.error?.message}
          submitLabel={manage ? "Save Settings" : "Read-only"} />
      </fieldset>
    </div>
  );
}
