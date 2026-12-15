"use client";

import { createCustomer, listCustomers, type Customer } from "@/lib/api/customers";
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