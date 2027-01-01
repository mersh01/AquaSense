export const SUPPORT_CATEGORIES = [
  { value: "SERVICE", labelKey: "support.categoryService", label: "Service" },
  { value: "BILLING", labelKey: "support.categoryBilling", label: "Billing" },
  { value: "TECHNICAL", labelKey: "support.categoryTechnical", label: "Technical" },
  { value: "METER", labelKey: "support.categoryMeter", label: "Meter" },
  { value: "OTHER", labelKey: "support.categoryOther", label: "Other" },
] as const;

type Translate = (key: string) => string;

export function categoryLabel(value: string | null | undefined, t?: Translate) {
  const match = SUPPORT_CATEGORIES.find((entry) => entry.value === value);
  if (!match) return value ?? "—";
  return t ? t(match.labelKey) : match.label;
}

const STATUS_LABELS: Record<string, { labelKey: string; label: string }> = {
  OPEN: { labelKey: "support.statusOpen", label: "Open" },
  IN_PROGRESS: { labelKey: "support.statusInProgress", label: "In progress" },
  RESOLVED: { labelKey: "support.statusResolved", label: "Resolved" },
  CLOSED: { labelKey: "support.statusClosed", label: "Closed" },
};

const PRIORITY_LABELS: Record<string, { labelKey: string; label: string }> = {
  LOW: { labelKey: "support.priorityLow", label: "Low" },
  NORMAL: { labelKey: "support.priorityNormal", label: "Normal" },
  HIGH: { labelKey: "support.priorityHigh", label: "High" },
  URGENT: { labelKey: "support.priorityUrgent", label: "Urgent" },
};

export function ticketStatusLabel(value: string, t?: Translate) {
  const match = STATUS_LABELS[value];
  if (!match) return value;
  return t ? t(match.labelKey) : match.label;
}

export function priorityLabel(value: string, t?: Translate) {
  const match = PRIORITY_LABELS[value];
  if (!match) return value;
  return t ? t(match.labelKey) : match.label;
}
