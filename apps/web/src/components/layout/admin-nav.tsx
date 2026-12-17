"use client";

import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import { getDevTenantId } from "@/lib/dev/tenant-session";
import { hasPermission, Permission } from "@/lib/permissions";
import Link from "next/link";
import { useEffect, useState } from "react";

/**
 * Tenant-scoped navigation from the current user's permission catalog.
 * When no tenant is selected or permissions cannot be loaded (typical dev basic-auth),
 * admin links remain visible; the backend still enforces access.
 */
export function AdminNav() {
  const [organizationVisible, setOrganizationVisible] = useState(true);
  const [customersVisible, setCustomersVisible] = useState(true);
  const [connectionsVisible, setConnectionsVisible] = useState(true);
  const [devicesVisible, setDevicesVisible] = useState(true);
  const [billingVisible, setBillingVisible] = useState(true);
  const [paymentsVisible, setPaymentsVisible] = useState(true);
  const [inventoryVisible, setInventoryVisible] = useState(true);
  const [maintenanceVisible, setMaintenanceVisible] = useState(true);
  const [alertsVisible, setAlertsVisible] = useState(true);
  const [reportsVisible, setReportsVisible] = useState(true);
  const [auditVisible, setAuditVisible] = useState(true);
  const [supportVisible, setSupportVisible] = useState(true);
  const [gisVisible, setGisVisible] = useState(true);
  const [workloadVisible, setWorkloadVisible] = useState(true);

  useEffect(() => {
    function refresh() {
      const tenantId = getDevTenantId();
      if (!tenantId) {
        setOrganizationVisible(true);
        setCustomersVisible(true);
        setConnectionsVisible(true);
        setDevicesVisible(true);
        setBillingVisible(true);
        setPaymentsVisible(true);
        setInventoryVisible(true);
        setMaintenanceVisible(true);
        setAlertsVisible(true);
        setReportsVisible(true);
        setAuditVisible(true);
        setSupportVisible(true);
        setGisVisible(true);
        setWorkloadVisible(true);
        return;
      }
      void fetchCurrentUserPermissions(tenantId)
        .then((result) => {
          setOrganizationVisible(
            hasPermission(result.permissionCodes, Permission.organizationRead),
          );
          setCustomersVisible(hasPermission(result.permissionCodes, Permission.customerRead));
          setConnectionsVisible(hasPermission(result.permissionCodes, Permission.connectionRead));
          setDevicesVisible(hasPermission(result.permissionCodes, Permission.deviceRead));
          setBillingVisible(
            hasPermission(result.permissionCodes, Permission.billingInvoiceRead) ||
              hasPermission(result.permissionCodes, Permission.billingPreviewRead) ||
              hasPermission(result.permissionCodes, Permission.billingPeriodRead),
          );
          setPaymentsVisible(hasPermission(result.permissionCodes, Permission.paymentRead));
          setInventoryVisible(
            hasPermission(result.permissionCodes, Permission.inventoryItemRead) ||
              hasPermission(result.permissionCodes, Permission.inventoryMovementRead) ||
              hasPermission(result.permissionCodes, Permission.inventorySerialRead),
          );
          setMaintenanceVisible(
            hasPermission(result.permissionCodes, Permission.maintenanceRequestRead) ||
              hasPermission(result.permissionCodes, Permission.maintenanceWorkOrderRead),
          );
          setAlertsVisible(hasPermission(result.permissionCodes, Permission.alertRead));
          setReportsVisible(hasPermission(result.permissionCodes, Permission.reportDashboardRead));
          setAuditVisible(hasPermission(result.permissionCodes, Permission.auditLogRead));
          setSupportVisible(hasPermission(result.permissionCodes, Permission.supportTicketRead));
          setGisVisible(hasPermission(result.permissionCodes, Permission.gisAssetRead));
          setWorkloadVisible(hasPermission(result.permissionCodes, Permission.tenantSettingsRead));
        })
        .catch(() => {
          setOrganizationVisible(true);
          setCustomersVisible(true);
          setConnectionsVisible(true);
          setDevicesVisible(true);
          setBillingVisible(true);
          setPaymentsVisible(true);
          setInventoryVisible(true);
          setMaintenanceVisible(true);
          setAlertsVisible(true);
          setReportsVisible(true);
          setAuditVisible(true);
          setSupportVisible(true);
          setGisVisible(true);
          setWorkloadVisible(true);
        });
    }
    refresh();
    window.addEventListener("aquasense-tenant-changed", refresh);
    return () => window.removeEventListener("aquasense-tenant-changed", refresh);
  }, []);

  if (
    !organizationVisible &&
    !customersVisible &&
    !connectionsVisible &&
    !devicesVisible &&
    !billingVisible &&
    !paymentsVisible &&
    !inventoryVisible &&
    !maintenanceVisible &&
    !alertsVisible &&
    !reportsVisible &&
    !auditVisible &&
    !supportVisible &&
    !gisVisible &&
    !workloadVisible
  ) {
    return null;
  }

  return (
    <>
      {workloadVisible ? (
        <Link href="/admin/workload" className="text-slate-600 hover:text-sky-800">
          Workload
        </Link>
      ) : null}
      {gisVisible ? (
        <Link href="/admin/gis" className="text-slate-600 hover:text-sky-800">
          GIS
        </Link>
      ) : null}
      {supportVisible ? (
        <Link href="/admin/support" className="text-slate-600 hover:text-sky-800">
          Support
        </Link>
      ) : null}
      {auditVisible ? (
        <Link href="/admin/audit" className="text-slate-600 hover:text-sky-800">
          Audit
        </Link>
      ) : null}
      {reportsVisible ? (
        <Link href="/admin/reports" className="text-slate-600 hover:text-sky-800">
          Reports
        </Link>
      ) : null}
      {alertsVisible ? (
        <Link href="/admin/alerts" className="text-slate-600 hover:text-sky-800">
          Alerts
        </Link>
      ) : null}
      {maintenanceVisible ? (
        <Link href="/admin/maintenance" className="text-slate-600 hover:text-sky-800">
          Maintenance
        </Link>
      ) : null}
      {inventoryVisible ? (
        <Link href="/admin/inventory" className="text-slate-600 hover:text-sky-800">
          Inventory
        </Link>
      ) : null}
      {paymentsVisible ? (
        <Link href="/admin/payments" className="text-slate-600 hover:text-sky-800">
          Payments
        </Link>
      ) : null}
      {billingVisible ? (
        <Link href="/admin/billing" className="text-slate-600 hover:text-sky-800">
          Billing
        </Link>
      ) : null}
      {devicesVisible ? (
        <Link href="/admin/devices" className="text-slate-600 hover:text-sky-800">
          Devices
        </Link>
      ) : null}
      {connectionsVisible ? (
        <Link href="/admin/connections" className="text-slate-600 hover:text-sky-800">
          Connections
        </Link>
      ) : null}
      {customersVisible ? (
        <Link href="/admin/customers" className="text-slate-600 hover:text-sky-800">
          Customers
        </Link>
      ) : null}
      {organizationVisible ? (
        <Link href="/admin/organization" className="text-slate-600 hover:text-sky-800">
          Organization
        </Link>
      ) : null}
    </>
  );
}