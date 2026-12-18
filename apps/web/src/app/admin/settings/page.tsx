"use client";

import { AppShell } from "@/components/layout/app-shell";
import { DynamicForm, type DynamicFieldConfig } from "@/components/shared";
import { getTenantSettings, patchTenantSettings } from "@/lib/api/settings";
import { useActiveTenantId, useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { z } from "zod";

const settingsSchema = z.object({
  billingNotificationsEnabled: z.boolean(),
  deviceOfflineThresholdHours: z.number().min(1).max(720),
  billingVatRatePercent: z.number().min(0).max(100),
  billingAdjustmentsRequireApproval: z.boolean(),
  paymentRefundsRequireApproval: z.boolean(),
  supportResponseTargetHours: z.number().min(1).max(720),
  supportResolutionTargetHours: z.number().min(1).max(2160),
  highConsumptionThresholdM3: z.number().positive(),
  leakMinFlowM3PerHour: z.number().positive(),
  manualReadingsRequireApproval: z.boolean(),
  maxHierarchyDepth: z.number().min(1).max(20),
});

type SettingsFormValues = z.infer<typeof settingsSchema>;

export default function TenantSettingsPage() {
  const tenantId = useActiveTenantId();
  const { can } = useTenantPermissions(tenantId);
  const queryClient = useQueryClient();
  const [savedNotice, setSavedNotice] = useState<string | null>(null);

  const canManage = can(Permission.tenantSettingsManage);

  const settingsQuery = useQuery({
    queryKey: ["tenant-settings", tenantId],
    queryFn: () => getTenantSettings(tenantId!),
    enabled: Boolean(tenantId),
  });

  const saveMutation = useMutation({
    mutationFn: (values: SettingsFormValues) =>
      patchTenantSettings(tenantId!, {
        general: {
          billingNotificationsEnabled: values.billingNotificationsEnabled,
          deviceOfflineThresholdHours: values.deviceOfflineThresholdHours,
          billingVatRatePercent: values.billingVatRatePercent,
          billingAdjustmentsRequireApproval: values.billingAdjustmentsRequireApproval,
          paymentRefundsRequireApproval: values.paymentRefundsRequireApproval,
          supportResponseTargetHours: values.supportResponseTargetHours,
          supportResolutionTargetHours: values.supportResolutionTargetHours,
          highConsumptionThresholdM3: values.highConsumptionThresholdM3,
          leakMinFlowM3PerHour: values.leakMinFlowM3PerHour,
          manualReadingsRequireApproval: values.manualReadingsRequireApproval,
        },
        organization: {
          maxHierarchyDepth: values.maxHierarchyDepth,
        },
      }),
    onSuccess: async () => {
      setSavedNotice("Tenant settings saved.");
      await queryClient.invalidateQueries({ queryKey: ["tenant-settings", tenantId] });
    },
  });

  const general = (settingsQuery.data?.settings?.general ?? {}) as Record<string, unknown>;
  const org = (settingsQuery.data?.settings?.organization ?? {}) as Record<string, unknown>;

  const defaultValues: SettingsFormValues | undefined = settingsQuery.data
    ? {
        billingNotificationsEnabled: Boolean(general.billingNotificationsEnabled ?? true),
        deviceOfflineThresholdHours: Number(general.deviceOfflineThresholdHours ?? 72),
        billingVatRatePercent: Number(general.billingVatRatePercent ?? 0),
        billingAdjustmentsRequireApproval: Boolean(
          general.billingAdjustmentsRequireApproval ?? false,
        ),
        paymentRefundsRequireApproval: Boolean(general.paymentRefundsRequireApproval ?? false),
        supportResponseTargetHours: Number(general.supportResponseTargetHours ?? 24),
        supportResolutionTargetHours: Number(general.supportResolutionTargetHours ?? 72),
        highConsumptionThresholdM3: Number(general.highConsumptionThresholdM3 ?? 50),
        leakMinFlowM3PerHour: Number(general.leakMinFlowM3PerHour ?? 0.5),
        manualReadingsRequireApproval: Boolean(general.manualReadingsRequireApproval ?? false),
        maxHierarchyDepth: Number(org.maxHierarchyDepth ?? 10),
      }
    : undefined;

  const fields: DynamicFieldConfig<keyof SettingsFormValues>[] = [
    {
      name: "billingVatRatePercent",
      label: "Billing VAT Rate (%)",
      type: "number",
      step: "0.01",
      min: 0,
      max: 100,
      disabled: !canManage,
    },
    {
      name: "deviceOfflineThresholdHours",
      label: "Device Offline Threshold (hours)",
      type: "number",
      min: 1,
      max: 720,
      disabled: !canManage,
    },
    {
      name: "supportResponseTargetHours",
      label: "Support SLA Response Target (hours)",
      type: "number",
      min: 1,
      max: 720,
      disabled: !canManage,
    },
    {
      name: "supportResolutionTargetHours",
      label: "Support SLA Resolution Target (hours)",
      type: "number",
      min: 1,
      max: 2160,
      disabled: !canManage,
    },
    {
      name: "highConsumptionThresholdM3",
      label: "High Consumption Alert Threshold (m3)",
      type: "number",
      step: "0.1",
      min: 0.1,
      disabled: !canManage,
    },
    {
      name: "leakMinFlowM3PerHour",
      label: "Leak Detection Flow Threshold (m3/h)",
      type: "number",
      step: "0.01",
      min: 0.01,
      disabled: !canManage,
    },
    {
      name: "maxHierarchyDepth",
      label: "Max Organization Hierarchy Depth",
      type: "number",
      min: 1,
      max: 20,
      disabled: !canManage,
    },
    {
      name: "billingNotificationsEnabled",
      label: "Enable Billing Notifications",
      type: "checkbox",
      disabled: !canManage,
    },
    {
      name: "billingAdjustmentsRequireApproval",
      label: "Require Maker-Checker Approval for Invoice Adjustments",
      type: "checkbox",
      disabled: !canManage,
    },
    {
      name: "paymentRefundsRequireApproval",
      label: "Require Maker-Checker Approval for Payment Refunds",
      type: "checkbox",
      disabled: !canManage,
    },
    {
      name: "manualReadingsRequireApproval",
      label: "Require Approval for Manual Meter Readings",
      type: "checkbox",
      disabled: !canManage,
    },
  ];

  return (
    <AppShell>
      <div className="space-y-6">
        <div>
          <h1 className="text-2xl font-semibold tracking-tight text-slate-900">Tenant Settings</h1>
          <p className="text-sm text-slate-600">
            Configure billing VAT, maker-checker approvals, telemetry thresholds, and SLA targets
            for the active utility.
          </p>
        </div>

        {!tenantId ? (
          <p className="rounded-md border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-800">
            Select a tenant in the header to view or update settings.
          </p>
        ) : null}

        {savedNotice ? (
          <p className="rounded-md border border-emerald-200 bg-emerald-50 px-4 py-2 text-sm text-emerald-800">
            {savedNotice}
          </p>
        ) : null}

        {tenantId && settingsQuery.isLoading ? (
          <p className="text-sm text-slate-500">Loading tenant settings...</p>
        ) : null}

        {tenantId && settingsQuery.error ? (
          <p className="text-sm text-rose-700">{settingsQuery.error.message}</p>
        ) : null}

        {tenantId && defaultValues ? (
          <div className="rounded-lg border border-slate-200 bg-white p-5 shadow-sm">
            <DynamicForm
              key={tenantId}
              schema={settingsSchema}
              fields={fields}
              defaultValues={defaultValues}
              onSubmit={async (values) => {
                setSavedNotice(null);
                await saveMutation.mutateAsync(values);
              }}
              busy={saveMutation.isPending}
              error={saveMutation.error?.message ?? null}
              submitLabel={canManage ? "Save Settings" : "Read-only"}
            />
          </div>
        ) : null}
      </div>
    </AppShell>
  );
}
