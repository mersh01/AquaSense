export const MAINTENANCE_ISSUE_TYPES = [
  { value: "LEAK", label: "Leak" },
  { value: "LEAK_REPORT", label: "Leak report" },
  { value: "REPAIR", label: "Repair" },
  { value: "FAULT", label: "Fault" },
  { value: "INSPECTION", label: "Inspection" },
  { value: "METER_FAULT", label: "Meter fault" },
  { value: "METER_CHECK", label: "Meter check" },
  { value: "METER_INSTALLATION", label: "Meter installation" },
  { value: "METER_REPLACEMENT", label: "Meter replacement" },
  { value: "METER_READING", label: "Meter reading" },
  { value: "RECONNECTION", label: "Reconnection" },
  { value: "MAINTENANCE", label: "Maintenance" },
  { value: "OTHER", label: "Other" },
] as const;

const SYSTEM_ISSUE_TYPE_LABELS: Record<string, string> = {
  PREVENTIVE: "Preventive",
};

export function issueTypeLabel(value: string | null | undefined) {
  return MAINTENANCE_ISSUE_TYPES.find((entry) => entry.value === value)?.label
    ?? (value ? SYSTEM_ISSUE_TYPE_LABELS[value] : undefined)
    ?? value
    ?? "—";
}

export function requestTargetLabel(request: {
  connectionNumber?: string | null;
  deviceSerial?: string | null;
}) {
  return request.connectionNumber || request.deviceSerial || "—";
}

export const REQUEST_STATUSES = [
  { value: "OPEN", label: "Open" },
  { value: "IN_PROGRESS", label: "In progress" },
  { value: "RESOLVED", label: "Resolved" },
  { value: "CANCELLED", label: "Cancelled" },
] as const;

export function statusLabel(value: string) {
  return REQUEST_STATUSES.find((entry) => entry.value === value)?.label
    ?? ({ ASSIGNED: "Assigned", SCHEDULED: "Scheduled", COMPLETED: "Completed", ACTIVE: "Active", INACTIVE: "Inactive" }[value] ?? value);
}
