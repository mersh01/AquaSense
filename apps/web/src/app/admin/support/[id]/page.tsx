"use client";

import {
  escalateSupportTicketPriority,
  getSupportTicket,
  addSupportTicketLink,
  listSupportTicketLinks,
  listSupportTicketStatusHistory,
  updateSupportTicketStatus,
  type SupportTicket,
  type SupportTicketLink,
  type SupportTicketStatusHistoryEntry,
} from "@/lib/api/support";
import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import { getDevTenantId } from "@/lib/dev/tenant-session";
import { hasPermission, Permission } from "@/lib/permissions";
import { SupportSlaPanel } from "@/components/support/support-sla-panel";
import Link from "next/link";
import { useParams } from "next/navigation";
import { useCallback, useEffect, useState } from "react";

const STATUSES = ["OPEN", "IN_PROGRESS", "RESOLVED", "CLOSED"] as const;

export default function SupportTicketDetailPage() {
  const params = useParams();
  const ticketId = typeof params.id === "string" ? params.id : "";
  const [tenantId, setTenantId] = useState<string | null>(null);
  const [ticket, setTicket] = useState<SupportTicket | null>(null);
  const [history, setHistory] = useState<SupportTicketStatusHistoryEntry[]>([]);
  const [links, setLinks] = useState<SupportTicketLink[]>([]);
  const [linkType, setLinkType] = useState("INVOICE");
  const [linkedEntityId, setLinkedEntityId] = useState("");
  const [canManage, setCanManage] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [status, setStatus] = useState("IN_PROGRESS");
  const [priority, setPriority] = useState("HIGH");
  const [notes, setNotes] = useState("");
  const [submitting, setSubmitting] = useState(false);

  const load = useCallback(async (activeTenantId: string, id: string) => {
    setError(null);
    const permissions = await fetchCurrentUserPermissions(activeTenantId).catch(() => null);
    setCanManage(
      permissions === null ||
        hasPermission(permissions.permissionCodes, Permission.supportTicketManage),
    );
    const [ticketRow, historyRows, linkRows] = await Promise.all([
      getSupportTicket(activeTenantId, id),
      listSupportTicketStatusHistory(activeTenantId, id),
      listSupportTicketLinks(activeTenantId, id),
    ]);
    setTicket(ticketRow);
    setHistory(historyRows);
    setLinks(linkRows);
    setStatus(ticketRow.status);
    setPriority(ticketRow.priority);
  }, []);

  useEffect(() => {
    const sync = () => {
      const id = getDevTenantId();
      setTenantId(id);
      if (id && ticketId) {
        void load(id, ticketId).catch((loadError) =>
          setError(loadError instanceof Error ? loadError.message : "Failed to load ticket"),
        );
      }
    };
    sync();
    window.addEventListener("aquasense-tenant-changed", sync);
    return () => window.removeEventListener("aquasense-tenant-changed", sync);
  }, [load, ticketId]);

  if (!ticket) {
    return <p className="text-sm text-slate-600">Loading ticket…</p>;
  }

  return (
    <div className="space-y-6">
      <Link href="/admin/support" className="text-sm text-sky-700 hover:underline">
        ← Back to support
      </Link>
      {error ? (
        <p className="text-sm text-red-700" role="alert">
          {error}
        </p>
      ) : null}
      <div>
        <h1 className="text-2xl font-semibold text-slate-900">
          {ticket.ticketNumber} — {ticket.subject}
        </h1>
        <p className="mt-1 text-sm text-slate-600">{ticket.description}</p>
        <p className="mt-2 text-xs text-slate-500">
          {ticket.status} · {ticket.priority} · assigned {ticket.assignedTo ?? "—"}
        </p>
      </div>
      <SupportSlaPanel ticket={ticket} />
      {tenantId && canManage ? (
        <section className="space-y-3 rounded-lg border border-slate-200 p-4">
          <h2 className="text-lg font-medium text-slate-800">Manage ticket</h2>
          <div className="grid gap-3 sm:grid-cols-2">
            <label className="block text-sm">
              <span className="text-slate-600">Status</span>
              <select
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                value={status}
                onChange={(e) => setStatus(e.target.value)}
              >
                {STATUSES.map((s) => (
                  <option key={s} value={s}>
                    {s}
                  </option>
                ))}
              </select>
            </label>
            <label className="block text-sm">
              <span className="text-slate-600">Escalate priority to</span>
              <select
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                value={priority}
                onChange={(e) => setPriority(e.target.value)}
              >
                <option value="HIGH">HIGH</option>
                <option value="URGENT">URGENT</option>
              </select>
            </label>
            <label className="block text-sm sm:col-span-2">
              <span className="text-slate-600">Notes (optional)</span>
              <input
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                value={notes}
                onChange={(e) => setNotes(e.target.value)}
              />
            </label>
          </div>
          <div className="flex flex-wrap gap-2">
            <button
              type="button"
              disabled={submitting}
              className="rounded bg-sky-700 px-3 py-1.5 text-sm text-white hover:bg-sky-800 disabled:opacity-50"
              onClick={() => {
                if (!tenantId) {
                  return;
                }
                setSubmitting(true);
                void updateSupportTicketStatus(tenantId, ticketId, status, notes)
                  .then(() => load(tenantId, ticketId))
                  .catch((submitError) =>
                    setError(submitError instanceof Error ? submitError.message : "Update failed"),
                  )
                  .finally(() => setSubmitting(false));
              }}
            >
              Update status
            </button>
            <button
              type="button"
              disabled={submitting}
              className="rounded bg-amber-700 px-3 py-1.5 text-sm text-white hover:bg-amber-800 disabled:opacity-50"
              onClick={() => {
                if (!tenantId) {
                  return;
                }
                setSubmitting(true);
                void escalateSupportTicketPriority(tenantId, ticketId, priority, notes)
                  .then(() => load(tenantId, ticketId))
                  .catch((submitError) =>
                    setError(submitError instanceof Error ? submitError.message : "Escalation failed"),
                  )
                  .finally(() => setSubmitting(false));
              }}
            >
              Escalate priority
            </button>
          </div>
        </section>
      ) : null}
      {tenantId && canManage ? (
        <section className="space-y-3 rounded-lg border border-slate-200 p-4">
          <h2 className="text-lg font-medium text-slate-800">Related records</h2>
          <ul className="space-y-1 text-sm text-slate-700">
            {links.map((row) => (
              <li key={row.id}>
                {row.linkType}
                {row.targetAccessible && row.displayLabel
                  ? `: ${row.displayLabel}`
                  : " (restricted)"}
              </li>
            ))}
          </ul>
          <div className="grid gap-2 sm:grid-cols-3">
            <select
              className="rounded border border-slate-300 px-2 py-1.5 text-sm"
              value={linkType}
              onChange={(e) => setLinkType(e.target.value)}
            >
              <option value="INVOICE">Invoice</option>
              <option value="DEVICE">Device</option>
              <option value="WORK_ORDER">Work order</option>
            </select>
            <input
              className="rounded border border-slate-300 px-2 py-1.5 text-sm sm:col-span-2"
              placeholder="Linked entity UUID"
              value={linkedEntityId}
              onChange={(e) => setLinkedEntityId(e.target.value)}
            />
          </div>
          <button
            type="button"
            disabled={submitting || !linkedEntityId.trim()}
            className="rounded bg-slate-700 px-3 py-1.5 text-sm text-white hover:bg-slate-800 disabled:opacity-50"
            onClick={() => {
              if (!tenantId) {
                return;
              }
              setSubmitting(true);
              void addSupportTicketLink(tenantId, ticketId, linkType, linkedEntityId.trim())
                .then(() => load(tenantId, ticketId))
                .catch((submitError) =>
                  setError(submitError instanceof Error ? submitError.message : "Link failed"),
                )
                .finally(() => setSubmitting(false));
            }}
          >
            Add link
          </button>
        </section>
      ) : null}
      <section>
        <h2 className="text-lg font-medium text-slate-800">Status history</h2>
        <ul className="mt-2 space-y-1 text-sm text-slate-700">
          {history.map((row) => (
            <li key={row.id} className="font-mono text-xs">
              {row.changedAt} · {row.fromStatus ?? "—"} → {row.toStatus}
              {row.notes ? ` · ${row.notes}` : ""}
            </li>
          ))}
        </ul>
      </section>
    </div>
  );
}