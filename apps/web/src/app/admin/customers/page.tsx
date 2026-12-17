"use client";

import {
  createCustomer,
  importCustomers,
  downloadCustomerImportCsvTemplate,
  importCustomersCsv,
  listCustomers,
  type Customer,
  type CustomerImportResult,
} from "@/lib/api/customers";
import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import { getDevTenantId } from "@/lib/dev/tenant-session";
import { hasPermission, Permission } from "@/lib/permissions";
import Link from "next/link";
import { useCallback, useEffect, useState } from "react";

export default function CustomersAdminPage() {
  const [tenantId, setTenantId] = useState<string | null>(null);
  const [customers, setCustomers] = useState<Customer[]>([]);
  const [canCreate, setCanCreate] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const [searchQ, setSearchQ] = useState("");
  const [customerNumber, setCustomerNumber] = useState("");
  const [fullName, setFullName] = useState("");
  const [customerType, setCustomerType] = useState("INDIVIDUAL");
  const [importJson, setImportJson] = useState(
    `{
  "rows": [
    {
      "customerNumber": "IMP-WEB-001",
      "customerType": "INDIVIDUAL",
      "fullName": "Imported Customer"
    }
  ]
}`,
  );
  const [importResult, setImportResult] = useState<CustomerImportResult | null>(null);
  const [importBusy, setImportBusy] = useState(false);

  const load = useCallback(async (activeTenantId: string, q?: string) => {
    setLoading(true);
    setError(null);
    try {
      const [page, permissions] = await Promise.all([
        listCustomers(activeTenantId, 0, 20, q),
        fetchCurrentUserPermissions(activeTenantId).catch(() => null),
      ]);
      setCustomers(page.content);
      setCanCreate(
        permissions === null ||
          hasPermission(permissions.permissionCodes, Permission.customerCreate),
      );
    } catch (loadError) {
      setCustomers([]);
      setError(loadError instanceof Error ? loadError.message : "Failed to load");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    const sync = () => {
      const id = getDevTenantId();
      setTenantId(id);
      if (id) {
        void load(id, searchQ);
      }
    };
    sync();
    window.addEventListener("aquasense-tenant-changed", sync);
    return () => window.removeEventListener("aquasense-tenant-changed", sync);
  }, [load, searchQ]);

  return (
    <div className="space-y-6">
      <h1 className="text-2xl font-semibold text-slate-900">Customers</h1>
      {!tenantId ? (
        <p className="text-sm text-slate-600">Select a tenant in the header to load customers.</p>
      ) : null}
      {error ? (
        <p className="text-sm text-red-700" role="alert">
          {error}
        </p>
      ) : null}
      {tenantId ? (
        <div className="flex flex-wrap gap-2 text-sm">
          <input
            className="rounded border border-slate-300 px-2 py-1"
            placeholder="Search name or number"
            value={searchQ}
            onChange={(e) => setSearchQ(e.target.value)}
          />
          <button
            type="button"
            className="rounded border border-slate-300 px-3 py-1"
            onClick={() => void load(tenantId, searchQ)}
          >
            Search
          </button>
        </div>
      ) : null}
      {loading ? <p className="text-sm text-slate-500">Loading…</p> : null}
      {tenantId && canCreate ? (
        <form
          className="grid gap-2 rounded-lg border border-slate-200 bg-white p-4 text-sm sm:grid-cols-2"
          onSubmit={(event) => {
            event.preventDefault();
            void (async () => {
              try {
                await createCustomer(tenantId, {
                  customerNumber,
                  customerType,
                  fullName,
                });
                setCustomerNumber("");
                setFullName("");
                await load(tenantId);
              } catch (submitError) {
                setError(
                  submitError instanceof Error ? submitError.message : "Create failed",
                );
              }
            })();
          }}
        >
          <input
            className="rounded border border-slate-300 px-2 py-1"
            placeholder="Customer number"
            value={customerNumber}
            onChange={(e) => setCustomerNumber(e.target.value)}
            required
          />
          <input
            className="rounded border border-slate-300 px-2 py-1"
            placeholder="Full name"
            value={fullName}
            onChange={(e) => setFullName(e.target.value)}
            required
          />
          <select
            className="rounded border border-slate-300 px-2 py-1 sm:col-span-2"
            value={customerType}
            onChange={(e) => setCustomerType(e.target.value)}
          >
            <option value="INDIVIDUAL">Individual</option>
            <option value="BUSINESS">Business</option>
            <option value="INSTITUTION">Institution</option>
            <option value="GOVERNMENT">Government</option>
          </select>
          <button
            type="submit"
            className="rounded bg-sky-700 px-3 py-1 text-white sm:col-span-2"
          >
            Register customer
          </button>
        </form>
      ) : null}
      {tenantId && canCreate ? (
        <section className="space-y-2 rounded-lg border border-slate-200 bg-white p-4 text-sm">
          <h2 className="font-medium text-slate-900">Batch import (JSON)</h2>
          <p className="text-slate-600">
            POST body shape: <code className="text-xs">{`{ "rows": [ ... ] }`}</code> (max 200 rows).
            Optional <code className="text-xs">connection</code> per row requires org unit id.
          </p>
          <textarea
            className="min-h-36 w-full rounded border border-slate-300 p-2 font-mono text-xs"
            value={importJson}
            onChange={(e) => setImportJson(e.target.value)}
            spellCheck={false}
          />
          <button
            type="button"
            disabled={importBusy}
            className="rounded bg-emerald-800 px-3 py-1 text-white disabled:opacity-50"
            onClick={() => {
              void (async () => {
                setImportBusy(true);
                setImportResult(null);
                setError(null);
                try {
                  const parsed = JSON.parse(importJson) as { rows?: unknown };
                  if (!Array.isArray(parsed.rows)) {
                    throw new Error('JSON must include a "rows" array');
                  }
                  const result = await importCustomers(tenantId, parsed.rows as never);
                  setImportResult(result);
                  await load(tenantId, searchQ);
                } catch (submitError) {
                  setError(
                    submitError instanceof Error ? submitError.message : "Import failed",
                  );
                } finally {
                  setImportBusy(false);
                }
              })();
            }}
          >
            {importBusy ? "Importing…" : "Run import"}
          </button>
          {importResult ? (
            <div className="rounded border border-slate-100 bg-slate-50 p-2 text-xs">
              <p>
                Submitted {importResult.submittedCount}: {importResult.successCount} succeeded,{" "}
                {importResult.errorCount} failed.
              </p>
              {importResult.errors.length > 0 ? (
                <ul className="mt-1 list-disc pl-4 text-red-800">
                  {importResult.errors.map((row) => (
                    <li key={`${row.rowIndex}-${row.code}`}>
                      Row {row.rowIndex} ({row.code}): {row.message}
                    </li>
                  ))}
                </ul>
              ) : null}
            </div>
          ) : null}
        </section>
      ) : null}
      {tenantId && canCreate ? (
        <section className="space-y-2 rounded-lg border border-slate-200 bg-white p-4 text-sm">
          <h2 className="font-medium text-slate-900">Batch import (CSV)</h2>
          <p className="text-slate-600">
            Header required. Columns:{" "}
            <code className="text-xs">
              customerNumber, customerType, fullName, phone, email, address, connectionNumber,
              organizationUnitId, serviceType, serviceAddress
            </code>{" "}
            (snake_case aliases accepted). Max 200 rows. Replace the sample{" "}
            <code className="text-xs">organizationUnitId</code> with a real org unit id from
            Organization admin.
          </p>
          <button
            type="button"
            className="rounded border border-slate-300 px-3 py-1 text-xs text-slate-800"
            disabled={importBusy}
            onClick={() => downloadCustomerImportCsvTemplate()}
          >
            Download CSV template
          </button>
          <input
            type="file"
            accept=".csv,text/csv,text/plain"
            className="block w-full text-xs"
            disabled={importBusy}
            onChange={(e) => {
              const file = e.target.files?.[0];
              if (!file || !tenantId) {
                return;
              }
              void (async () => {
                setImportBusy(true);
                setImportResult(null);
                setError(null);
                try {
                  const csvText = await file.text();
                  const result = await importCustomersCsv(tenantId, csvText);
                  setImportResult(result);
                  await load(tenantId, searchQ);
                } catch (submitError) {
                  setError(
                    submitError instanceof Error ? submitError.message : "CSV import failed",
                  );
                } finally {
                  setImportBusy(false);
                  e.target.value = "";
                }
              })();
            }}
          />
        </section>
      ) : null}
      {customers.length > 0 ? (
        <table className="w-full border-collapse text-sm">
          <thead>
            <tr className="border-b text-left text-slate-600">
              <th className="py-2">Number</th>
              <th className="py-2">Name</th>
              <th className="py-2">Type</th>
              <th className="py-2">Status</th>
            </tr>
          </thead>
          <tbody>
            {customers.map((row) => (
              <tr key={row.id} className="border-b border-slate-100">
                <td className="py-2">{row.customerNumber}</td>
                <td className="py-2">
                  <Link
                    href={`/admin/customers/${row.id}`}
                    className="text-sky-800 hover:underline"
                  >
                    {row.fullName}
                  </Link>
                </td>
                <td className="py-2">{row.customerType}</td>
                <td className="py-2">{row.status}</td>
              </tr>
            ))}
          </tbody>
        </table>
      ) : tenantId && !loading ? (
        <p className="text-sm text-slate-500">No customers registered yet.</p>
      ) : null}
    </div>
  );
}