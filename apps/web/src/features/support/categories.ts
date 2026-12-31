export const SUPPORT_CATEGORIES = [
  { value: "SERVICE", label: "Service" },
  { value: "BILLING", label: "Billing" },
  { value: "TECHNICAL", label: "Technical" },
  { value: "METER", label: "Meter" },
  { value: "OTHER", label: "Other" },
] as const;

export function categoryLabel(value: string | null | undefined) {
  return SUPPORT_CATEGORIES.find((entry) => entry.value === value)?.label ?? value ?? "—";
}

export function ticketStatusLabel(value: string) {
  return ({
    OPEN: "Open",
    IN_PROGRESS: "In progress",
    RESOLVED: "Resolved",
    CLOSED: "Closed",
  }[value] ?? value);
}

export function priorityLabel(value: string) {
  return ({
    LOW: "Low",
    NORMAL: "Normal",
    HIGH: "High",
    URGENT: "Urgent",
  }[value] ?? value);
}
