export const MAINTENANCE_ISSUE_TYPES = [
  { value: "LEAK", labelKey: "maintenance.issueLeak", label: "Leak" },
  { value: "LEAK_REPORT", labelKey: "maintenance.issueLeakReport", label: "Leak report" },
  { value: "REPAIR", labelKey: "maintenance.issueRepair", label: "Repair" },
  { value: "FAULT", labelKey: "maintenance.issueFault", label: "Fault" },
  { value: "INSPECTION", labelKey: "maintenance.issueInspection", label: "Inspection" },
  { value: "METER_FAULT", labelKey: "maintenance.issueMeterFault", label: "Meter fault" },
  { value: "METER_CHECK", labelKey: "maintenance.issueMeterCheck", label: "Meter check" },
  { value: "METER_INSTALLATION", labelKey: "maintenance.issueMeterInstallation", label: "Meter installation" },
  { value: "METER_REPLACEMENT", labelKey: "maintenance.issueMeterReplacement", label: "Meter replacement" },
  { value: "METER_READING", labelKey: "maintenance.issueMeterReading", label: "Meter reading" },
  { value: "RECONNECTION", labelKey: "maintenance.issueReconnection", label: "Reconnection" },
  { value: "MAINTENANCE", labelKey: "maintenance.issueMaintenance", label: "Maintenance" },
  { value: "OTHER", labelKey: "maintenance.issueOther", label: "Other" },
] as const;

const SYSTEM_ISSUE_TYPE_KEYS: Record<string, { labelKey: string; label: string }> = {
  PREVENTIVE: { labelKey: "maintenance.issuePreventive", label: "Preventive" },
};

type Translate = (key: string) => string;

export function issueTypeLabel(value: string | null | undefined, t?: Translate) {
  const match = MAINTENANCE_ISSUE_TYPES.find((entry) => entry.value === value)
    ?? (value ? SYSTEM_ISSUE_TYPE_KEYS[value] : undefined);
  if (!match) return value ?? "—";
  return t ? t(match.labelKey) : match.label;
}

export function requestTargetLabel(request: {
  connectionNumber?: string | null;
  deviceSerial?: string | null;
}) {
  return request.connectionNumber || request.deviceSerial || "—";
}

export const REQUEST_STATUSES = [
  { value: "OPEN", labelKey: "maintenance.statusOpen", label: "Open" },
  { value: "IN_PROGRESS", labelKey: "maintenance.statusInProgress", label: "In progress" },
  { value: "RESOLVED", labelKey: "maintenance.statusResolved", label: "Resolved" },
  { value: "CANCELLED", labelKey: "maintenance.statusCancelled", label: "Cancelled" },
] as const;

const EXTRA_STATUS: Record<string, { labelKey: string; label: string }> = {
  ASSIGNED: { labelKey: "maintenance.statusAssigned", label: "Assigned" },
  SCHEDULED: { labelKey: "maintenance.statusScheduled", label: "Scheduled" },
  COMPLETED: { labelKey: "maintenance.statusCompleted", label: "Completed" },
  ACTIVE: { labelKey: "maintenance.statusActive", label: "Active" },
  INACTIVE: { labelKey: "maintenance.statusInactive", label: "Inactive" },
};

export function statusLabel(value: string, t?: Translate) {
  const match = REQUEST_STATUSES.find((entry) => entry.value === value) ?? EXTRA_STATUS[value];
  if (!match) return value;
  return t ? t(match.labelKey) : match.label;
}
