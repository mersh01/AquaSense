/** Stable permission codes (must match backend catalog). Used for UI visibility only — APIs enforce authorization. */

export const Permission = {
  organizationRead: "organization.read",
  organizationManage: "organization.manage",
  tenantSettingsRead: "tenant.settings.read",
  tenantSettingsManage: "tenant.settings.manage",
  roleRead: "role.read",
  roleManage: "role.manage",
  customerRead: "customer.read",
  customerCreate: "customer.create",
  customerUpdate: "customer.update",
  connectionRead: "connection.read",
  connectionCreate: "connection.create",
  connectionUpdate: "connection.update",
  deviceRead: "device.read",
  deviceCreate: "device.create",
  deviceUpdate: "device.update",
  deviceCredentialRevoke: "device.credential.revoke",
  billingPeriodRead: "billing.period.read",
  billingPreviewRead: "billing.preview.read",
  billingInvoiceRead: "billing.invoice.read",
  billingInvoiceIssue: "billing.invoice.issue",
  billingInvoiceCancel: "billing.invoice.cancel",
  billingInvoiceAdjust: "billing.invoice.adjust",
  billingInvoiceAdjustApprove: "billing.invoice.adjust.approve",
  paymentRead: "payment.read",
  paymentRecord: "payment.record",
  paymentRefund: "payment.refund",
  paymentRefundApprove: "payment.refund.approve",
  paymentReconcile: "payment.reconcile",
  tariffRead: "tariff.read",
  inventoryItemRead: "inventory.item.read",
  inventoryMovementRead: "inventory.movement.read",
  inventorySerialRead: "inventory.serial.read",
  maintenanceRequestRead: "maintenance.request.read",
  maintenanceWorkOrderRead: "maintenance.workorder.read",
  maintenanceWorkOrderManage: "maintenance.workorder.manage",
} as const;

export function hasPermission(
  permissionCodes: readonly string[],
  required: string,
): boolean {
  return permissionCodes.includes(required);
}