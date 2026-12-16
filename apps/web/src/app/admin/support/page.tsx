"use client";

import { listConnections, type ServiceConnection } from "@/lib/api/connections";
import { listCustomers, type Customer } from "@/lib/api/customers";
import {
  createSupportTicket,
  listSupportSlaOverdue,
  listSupportTickets,
  type SupportTicket,
} from "@/lib/api/support";
import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import { getDevTenantId } from "@/lib/dev/tenant-session";
import { hasPermission, Permission } from "@/lib/permissions";
import Link from "next/link";
import { useCallback, useEffect, useState } from "react";

export default function SupportAdminPage() {
  const [tenantId, setTenantId] = useState<string | null>(null);
  const [visible, setVisible] = useState(true);
  const [canCreate, setCanCreate] = useState(false);
  const [tickets, setTickets] = useState<SupportTicket[]>([]);
  const [overdueTickets, setOverdueTickets] = useState<SupportTicket[]>([]);
  const [customers, setCustomers] = useState<Customer[]>([]);
  const [connections, setConnections] = useState<ServiceConnection[]>([]);
  const [customerId, setCustomerId] = useState("");
  const [connectionId, setConnectionId] = useState("");
  const [category, setCategory] = useState("BILLING");
  const [subject, setSubject] = useState("");
  const [description, setDescription] = useState("");
  const [priority, setPriority] = useState("NORMAL");
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const [submitting, setSubmitting] = useState(false);

  const load = useCallback(async (activeTenantId: string) => {
    setLoading(true);
    setError(null);
    try {
      const permissions = await fetchCurrentUserPermissions(activeTenantId).catch(() => null);
      const canRead =
        permissions === null || hasPermission(permissions.permissionCodes, Permission.supportTicketRead);
      setVisible(canRead);
      setCanCreate(
        permissions === null ||
          hasPermission(permissions.permissionCodes, Permission.supportTicketCreate),
      );
      if (!canRead) {
        return;
      }
      const [ticketPage, customerPage, connectionPage, overdue] = await Promise.all([
        listSupportTickets(activeTenantId),
        listCustomers(activeTenantId, 0, 50),
        listConnections(activeTenantId, 0, 50),
        listSupportSlaOverdue(activeTenantId).catch(() => []),
      ]);
      setTickets(ticketPage.content);
      setOverdueTickets(overdue);
      setCustomers(customerPage.content);
      setConnections(connectionPage.content);
    } catch (loadError) {
      setError(loadError instanceof Error ? loadError.message : "Failed to load support tickets");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    const sync = () => {
      const id = getDevTenantId();
      setTenantId(id);
      if (id) {
        void load(id);
      }
    };
    sync();
    window.addEventListener("aquasense-tenant-changed", sync);
    return () => window.removeEventListener("aquasense-tenant-changed", sync);
  }, [load]);

  return (
    <div className="space-y-8">
      <div>
        <h1 className="text-2xl font-semibold text-slate-900">Support</h1>
        <p className="mt-1 text-sm text-slate-600">
          Staff tickets; customers can use Portal or linked accounts for self-service.
        </p>
      </div>
      {visible && overdueTickets.length > 0 ? (
        <section className="rounded-lg border border-amber-200 bg-amber-50 p-4">
          <h2 className="text-sm font-medium text-amber-900">SLA overdue</h2>
          <ul className="mt-2 space-y-1 text-sm text-amber-950">
            {overdueTickets.map((row) => (
              <li key={row.id}>
                <Link href={`/admin/support/${row.id}`} className="font-mono text-xs hover:underline">
                  {row.ticketNumber}
                </Link>{" "}
                — {row.subject} ({row.status})
                {row.slaResolutionDueAt ? (
                  <span className="text-xs text-amber-800">
                    {" "}
                    · resolution due {new Date(row.slaResolutionDueAt).toLocaleString()}
                  </span>
                ) : null}
              </li>
            ))}
          </ul>
        </section>
      ) : null}
      {!visible ? (
        <p className="text-sm text-slate-600">You do not have permission to view support tickets.</p>
      ) : null}
      {error ? (
        <p className="text-sm text-red-700" role="alert">
          {error}
        </p>
      ) : null}
      {tenantId && canCreate && !loading ? (
        <form
          className="space-y-3 rounded-lg border border-slate-200 p-4"
          onSubmit={(event) => {
            event.preventDefault();
            if (!customerId || !subject.trim() || !description.trim()) {
              return;
            }
            setSubmitting(true);
            void createSupportTicket(tenantId, {
              customerId,
              serviceConnectionId: connectionId || undefined,
              category,
              subject: subject.trim(),
              description: description.trim(),
              priority,
            })
              .then(() => {
                setSubject("");
                setDescription("");
                return load(tenantId);
              })
              .catch((submitError) =>
                setError(submitError instanceof Error ? submitError.message : "Create failed"),
              )
              .finally(() => setSubmitting(false));
          }}
        >
          <h2 className="text-lg font-medium text-slate-800">New ticket</h2>
          <div className="grid gap-3 sm:grid-cols-2">
            <label className="block text-sm">
              <span className="text-slate-600">Customer</span>
              <select
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                value={customerId}
                onChange={(e) => setCustomerId(e.target.value)}
                required
              >
                <option value="">Select…</option>
                {customers.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.fullName}
                  </option>
                ))}
              </select>
            </label>
            <label className="block text-sm">
              <span className="text-slate-600">Connection (optional)</span>
              <select
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                value={connectionId}
                onChange={(e) => setConnectionId(e.target.value)}
              >
                <option value="">None</option>
                {connections
                  .filter((c) => !customerId || c.customerId === customerId)
                  .map((c) => (
                    <option key={c.id} value={c.id}>
                      {c.connectionNumber}
                    </option>
                  ))}
              </select>
            </label>
            <label className="block text-sm">
              <span className="text-slate-600">Category</span>
              <input
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                value={category}
                onChange={(e) => setCategory(e.target.value)}
                required
              />
            </label>
            <label className="block text-sm">
              <span className="text-slate-600">Priority</span>
              <select
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                value={priority}
                onChange={(e) => setPriority(e.target.value)}
              >
                <option value="LOW">LOW</option>
                <option value="NORMAL">NORMAL</option>
                <option value="HIGH">HIGH</option>
                <option value="URGENT">URGENT</option>
              </select>
            </label>
            <label className="block text-sm sm:col-span-2">
              <span className="text-slate-600">Subject</span>
              <input
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                value={subject}
                onChange={(e) => setSubject(e.target.value)}
                required
              />
            </label>
            <label className="block text-sm sm:col-span-2">
              <span className="text-slate-600">Description</span>
              <textarea
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                rows={3}
                value={description}
                onChange={(e) => setDescription(e.target.value)}
                required
              />
            </label>
          </div>
          <button
            type="submit"
            disabled={submitting}
            className="rounded bg-sky-700 px-3 py-1.5 text-sm text-white hover:bg-sky-800 disabled:opacity-50"
          >
            {submitting ? "Creating…" : "Create ticket"}
          </button>
        </form>
      ) : null}
      {visible && tenantId && !loading ? (
        <section className="overflow-x-auto rounded border border-slate-200">
          <table className="min-w-full text-left text-sm">
            <thead className="bg-slate-50 text-slate-600">
              <tr>
                <th className="px-3 py-2">Number</th>
                <th className="px-3 py-2">Subject</th>
                <th className="px-3 py-2">Category</th>
                <th className="px-3 py-2">Status</th>
                <th className="px-3 py-2">Priority</th>
                <th className="px-3 py-2">Details</th>
              </tr>
            </thead>
            <tbody>
              {tickets.map((row) => (
                <tr key={row.id} className="border-t border-slate-100">
                  <td className="px-3 py-2 font-mono text-xs">{row.ticketNumber}</td>
                  <td className="px-3 py-2">{row.subject}</td>
                  <td className="px-3 py-2">{row.category}</td>
                  <td className="px-3 py-2">{row.status}</td>
                  <td className="px-3 py-2">{row.priority}</td>
                  <td className="px-3 py-2">
                    <Link href={`/admin/support/${row.id}`} className="text-sky-700 hover:underline">
                      View
                    </Link>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          {tickets.length === 0 ? <p className="p-3 text-sm text-slate-500">No tickets yet.</p> : null}
        </section>
      ) : null}
    </div>
  );
}