"use client";

import {
  createPortalSupportTicket,
  getPortalAccount,
  getPortalConsumption,
  getPortalInvoice,
  getPortalSupportTicket,
  listPortalInvoices,
  listPortalServiceRequests,
  listPortalSupportTickets,
  submitPortalServiceRequest,
  type PortalAccountOverview,
  type PortalConsumptionView,
  type PortalInvoiceDetail,
  type PortalInvoiceSummary,
  type PortalServiceRequest,
  type PortalSupportTicket,
} from "@/lib/api/portal";
import { getDevTenantId } from "@/lib/dev/tenant-session";
import { useCallback, useEffect, useState } from "react";

export default function CustomerPortalPage() {
  const [tenantId, setTenantId] = useState<string | null>(null);
  const [overview, setOverview] = useState<PortalAccountOverview | null>(null);
  const [selectedConnectionId, setSelectedConnectionId] = useState<string>("");
  const [consumption, setConsumption] = useState<PortalConsumptionView | null>(null);
  const [invoices, setInvoices] = useState<PortalInvoiceSummary[]>([]);
  const [selectedInvoice, setSelectedInvoice] = useState<PortalInvoiceDetail | null>(null);
  const [serviceRequests, setServiceRequests] = useState<PortalServiceRequest[]>([]);
  const [issueType, setIssueType] = useState("LEAK_REPORT");
  const [priority, setPriority] = useState("NORMAL");
  const [reqDescription, setReqDescription] = useState("");
  const [supportTickets, setSupportTickets] = useState<PortalSupportTicket[]>([]);
  const [selectedSupportTicket, setSelectedSupportTicket] = useState<PortalSupportTicket | null>(null);
  const [ticketCategory, setTicketCategory] = useState("SERVICE");
  const [ticketPriority, setTicketPriority] = useState("NORMAL");
  const [ticketSubject, setTicketSubject] = useState("");
  const [ticketDescription, setTicketDescription] = useState("");
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const loadPortal = useCallback(async (activeTenantId: string) => {
    setLoading(true);
    setError(null);
    try {
      const [accountData, invoicePage, reqPage, ticketPage] = await Promise.all([
        getPortalAccount(activeTenantId),
        listPortalInvoices(activeTenantId, 0, 20),
        listPortalServiceRequests(activeTenantId, 0, 20).catch(() => ({ content: [] })),
        listPortalSupportTickets(activeTenantId, 0, 20).catch(() => ({ content: [] })),
      ]);
      setOverview(accountData);
      setInvoices(invoicePage.content);
      setServiceRequests(reqPage.content);
      setSupportTickets(ticketPage.content);
      setSelectedSupportTicket(null);
      if (accountData.connections.length > 0) {
        const firstConnId = accountData.connections[0].id;
        setSelectedConnectionId(firstConnId);
        const consumptionData = await getPortalConsumption(activeTenantId, firstConnId);
        setConsumption(consumptionData);
      } else {
        setSelectedConnectionId("");
        setConsumption(null);
      }
    } catch (e) {
      setError(e instanceof Error ? e.message : "Failed to load customer portal");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    const syncTenant = () => {
      const current = getDevTenantId();
      setTenantId(current);
      if (current) {
        void loadPortal(current);
      }
    };
    syncTenant();
    window.addEventListener("aquasense-tenant-changed", syncTenant);
    return () => window.removeEventListener("aquasense-tenant-changed", syncTenant);
  }, [loadPortal]);

  async function handleConnectionChange(connectionId: string) {
    setSelectedConnectionId(connectionId);
    if (!tenantId || !connectionId) return;
    try {
      const data = await getPortalConsumption(tenantId, connectionId);
      setConsumption(data);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Failed to load consumption");
    }
  }

  async function handleViewInvoice(invoiceId: string) {
    if (!tenantId) return;
    try {
      const detail = await getPortalInvoice(tenantId, invoiceId);
      setSelectedInvoice(detail);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Failed to load invoice detail");
    }
  }

  async function handleViewSupportTicket(ticketId: string) {
    if (!tenantId) return;
    try {
      const detail = await getPortalSupportTicket(tenantId, ticketId);
      setSelectedSupportTicket(detail);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Failed to load support ticket");
    }
  }

  async function handleSubmitSupportTicket(e: React.FormEvent) {
    e.preventDefault();
    if (!tenantId || !selectedConnectionId || !ticketSubject.trim() || !ticketDescription.trim()) return;
    setError(null);
    try {
      await createPortalSupportTicket(tenantId, {
        serviceConnectionId: selectedConnectionId,
        category: ticketCategory,
        subject: ticketSubject.trim(),
        description: ticketDescription.trim(),
        priority: ticketPriority,
      });
      setTicketSubject("");
      setTicketDescription("");
      const updated = await listPortalSupportTickets(tenantId, 0, 20);
      setSupportTickets(updated.content);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Failed to create support ticket");
    }
  }

  async function handleSubmitServiceRequest(e: React.FormEvent) {
    e.preventDefault();
    if (!tenantId || !selectedConnectionId || !reqDescription.trim()) return;
    setError(null);
    try {
      await submitPortalServiceRequest(tenantId, {
        serviceConnectionId: selectedConnectionId,
        issueType,
        description: reqDescription.trim(),
        priority,
      });
      setReqDescription("");
      const updated = await listPortalServiceRequests(tenantId, 0, 20);
      setServiceRequests(updated.content);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Failed to submit service request");
    }
  }

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold text-slate-900">Customer Portal</h1>
        <p className="text-sm text-slate-600">
          View your account, consumption, invoices, service requests, and support tickets.
        </p>
      </div>

      {!tenantId && (
        <div className="rounded-md border border-amber-200 bg-amber-50 p-4 text-sm text-amber-800">
          Select an active tenant in the header to access the customer portal.
        </div>
      )}

      {error && (
        <div className="rounded-md border border-rose-200 bg-rose-50 p-4 text-sm text-rose-800">
          {error}
        </div>
      )}

      {loading && <p className="text-sm text-slate-500">Loading portal...</p>}

      {overview && (
        <>
          <section className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm">
            <h2 className="text-lg font-medium text-slate-900">Account Overview</h2>
            <div className="mt-3 grid gap-3 sm:grid-cols-3 text-sm">
              <div>
                <div className="text-slate-500">Customer</div>
                <div className="font-medium text-slate-900">
                  {overview.customer.fullName} ({overview.customer.customerNumber})
                </div>
              </div>
              <div>
                <div className="text-slate-500">Status</div>
                <div className="font-medium text-slate-900">{overview.customer.status}</div>
              </div>
              <div>
                <div className="text-slate-500">Accounts</div>
                <div className="font-medium text-slate-900">
                  {overview.accounts.map((a) => `${a.accountNumber} (${a.status})`).join(", ") || "—"}
                </div>
              </div>
            </div>
          </section>

          <section className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm space-y-3">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <h2 className="text-lg font-medium text-slate-900">Validated Consumption (Last 30 Days)</h2>
              {overview.connections.length > 0 && (
                <select
                  value={selectedConnectionId}
                  onChange={(e) => void handleConnectionChange(e.target.value)}
                  className="rounded-md border border-slate-300 px-3 py-1.5 text-sm"
                >
                  {overview.connections.map((c) => (
                    <option key={c.id} value={c.id}>
                      {c.connectionNumber} ({c.status})
                    </option>
                  ))}
                </select>
              )}
            </div>

            {consumption ? (
              consumption.hasActiveMeter ? (
                <div className="grid gap-3 sm:grid-cols-3 text-sm">
                  <div>
                    <div className="text-slate-500">Meter ID</div>
                    <div className="font-medium text-slate-900">{consumption.externalDeviceId}</div>
                  </div>
                  <div>
                    <div className="text-slate-500">Billable Consumption</div>
                    <div className="font-semibold text-sky-700">
                      {consumption.billableConsumption} {consumption.unit ?? "m3"}
                    </div>
                  </div>
                  <div>
                    <div className="text-slate-500">Validated Intervals</div>
                    <div className="font-medium text-slate-900">{consumption.billableIntervalCount}</div>
                  </div>
                </div>
              ) : (
                <p className="text-sm text-slate-500">No active meter installed on this service connection.</p>
              )
            ) : (
              <p className="text-sm text-slate-500">No service connections found.</p>
            )}
          </section>

          <section className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm space-y-3">
            <h2 className="text-lg font-medium text-slate-900">Issued Invoices</h2>
            {invoices.length === 0 ? (
              <p className="text-sm text-slate-500">No issued invoices yet.</p>
            ) : (
              <div className="overflow-x-auto">
                <table className="min-w-full divide-y divide-slate-200 text-sm">
                  <thead>
                    <tr className="text-left text-slate-500">
                      <th className="py-2 pr-4">Invoice #</th>
                      <th className="py-2 pr-4">Issue Date</th>
                      <th className="py-2 pr-4">Due Date</th>
                      <th className="py-2 pr-4">Total</th>
                      <th className="py-2 pr-4">Balance Due</th>
                      <th className="py-2">Action</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {invoices.map((inv) => (
                      <tr key={inv.id}>
                        <td className="py-2 pr-4 font-medium text-slate-900">{inv.invoiceNumber}</td>
                        <td className="py-2 pr-4">{inv.issueDate}</td>
                        <td className="py-2 pr-4">{inv.dueDate}</td>
                        <td className="py-2 pr-4">
                          {inv.totalAmount} {inv.currencyCode}
                        </td>
                        <td className="py-2 pr-4 font-medium">
                          {inv.balanceDue} {inv.currencyCode}
                        </td>
                        <td className="py-2">
                          <button
                            type="button"
                            onClick={() => void handleViewInvoice(inv.id)}
                            className="text-sky-700 hover:underline"
                          >
                            View details
                          </button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>

          {selectedInvoice && (
            <section className="rounded-lg border border-sky-200 bg-sky-50/40 p-4 space-y-3">
              <div className="flex items-center justify-between">
                <h3 className="text-base font-semibold text-slate-900">
                  Invoice {selectedInvoice.invoiceNumber}
                </h3>
                <button
                  type="button"
                  onClick={() => setSelectedInvoice(null)}
                  className="text-xs text-slate-600 hover:underline"
                >
                  Close
                </button>
              </div>
              <div className="text-sm text-slate-700">
                Tariff: {selectedInvoice.tariffName} ({selectedInvoice.tariffCode}) · Consumption:{" "}
                {selectedInvoice.billableConsumption} {selectedInvoice.consumptionUnit ?? "m3"} · Balance Due:{" "}
                <strong>
                  {selectedInvoice.balanceDue} {selectedInvoice.currencyCode}
                </strong>
              </div>
              <table className="min-w-full divide-y divide-slate-200 text-sm">
                <thead>
                  <tr className="text-left text-slate-500">
                    <th className="py-1.5 pr-4">Description</th>
                    <th className="py-1.5 pr-4">Qty</th>
                    <th className="py-1.5 pr-4">Unit Price</th>
                    <th className="py-1.5">Amount</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {selectedInvoice.items.map((item) => (
                    <tr key={item.lineNumber}>
                      <td className="py-1.5 pr-4">{item.description}</td>
                      <td className="py-1.5 pr-4">{item.quantity}</td>
                      <td className="py-1.5 pr-4">{item.unitPrice}</td>
                      <td className="py-1.5">{item.amount}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </section>
          )}

          <section className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm space-y-4">
            <h2 className="text-lg font-medium text-slate-900">Service Requests</h2>
            {selectedConnectionId && (
              <form onSubmit={(e) => void handleSubmitServiceRequest(e)} className="grid gap-3 sm:grid-cols-4">
                <select
                  value={issueType}
                  onChange={(e) => setIssueType(e.target.value)}
                  className="rounded-md border border-slate-300 px-3 py-1.5 text-sm"
                >
                  <option value="LEAK_REPORT">LEAK_REPORT</option>
                  <option value="METER_CHECK">METER_CHECK</option>
                  <option value="RECONNECTION">RECONNECTION</option>
                  <option value="OTHER">OTHER</option>
                </select>
                <select
                  value={priority}
                  onChange={(e) => setPriority(e.target.value)}
                  className="rounded-md border border-slate-300 px-3 py-1.5 text-sm"
                >
                  <option value="LOW">LOW</option>
                  <option value="NORMAL">NORMAL</option>
                  <option value="HIGH">HIGH</option>
                  <option value="URGENT">URGENT</option>
                </select>
                <input
                  type="text"
                  required
                  value={reqDescription}
                  onChange={(e) => setReqDescription(e.target.value)}
                  placeholder="Describe the issue..."
                  className="rounded-md border border-slate-300 px-3 py-1.5 text-sm"
                />
                <button
                  type="submit"
                  className="rounded-md bg-sky-700 px-4 py-1.5 text-sm font-medium text-white hover:bg-sky-800"
                >
                  Submit Request
                </button>
              </form>
            )}
            {serviceRequests.length === 0 ? (
              <p className="text-sm text-slate-500">No service requests submitted yet.</p>
            ) : (
              <div className="overflow-x-auto">
                <table className="min-w-full divide-y divide-slate-200 text-sm">
                  <thead>
                    <tr className="text-left text-slate-500">
                      <th className="py-2 pr-4">Issue Type</th>
                      <th className="py-2 pr-4">Priority</th>
                      <th className="py-2 pr-4">Request Status</th>
                      <th className="py-2 pr-4">Work Order Progress</th>
                      <th className="py-2">Description</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {serviceRequests.map((req) => (
                      <tr key={req.id}>
                        <td className="py-2 pr-4 font-medium text-slate-900">{req.issueType}</td>
                        <td className="py-2 pr-4">{req.priority}</td>
                        <td className="py-2 pr-4">{req.status}</td>
                        <td className="py-2 pr-4">{req.workOrderStatus ?? "PENDING_DISPATCH"}</td>
                        <td className="py-2">{req.description}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>

          <section className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm space-y-4">
            <h2 className="text-lg font-medium text-slate-900">Support Tickets</h2>
            {selectedConnectionId && (
              <form
                onSubmit={(e) => void handleSubmitSupportTicket(e)}
                className="grid gap-3 sm:grid-cols-2 lg:grid-cols-6"
              >
                <select
                  value={ticketCategory}
                  onChange={(e) => setTicketCategory(e.target.value)}
                  className="rounded-md border border-slate-300 px-3 py-1.5 text-sm"
                >
                  <option value="BILLING">BILLING</option>
                  <option value="SERVICE">SERVICE</option>
                  <option value="TECHNICAL">TECHNICAL</option>
                  <option value="OTHER">OTHER</option>
                </select>
                <select
                  value={ticketPriority}
                  onChange={(e) => setTicketPriority(e.target.value)}
                  className="rounded-md border border-slate-300 px-3 py-1.5 text-sm"
                >
                  <option value="LOW">LOW</option>
                  <option value="NORMAL">NORMAL</option>
                  <option value="HIGH">HIGH</option>
                </select>
                <input
                  type="text"
                  required
                  value={ticketSubject}
                  onChange={(e) => setTicketSubject(e.target.value)}
                  placeholder="Subject"
                  className="rounded-md border border-slate-300 px-3 py-1.5 text-sm lg:col-span-2"
                />
                <input
                  type="text"
                  required
                  value={ticketDescription}
                  onChange={(e) => setTicketDescription(e.target.value)}
                  placeholder="Describe the issue..."
                  className="rounded-md border border-slate-300 px-3 py-1.5 text-sm lg:col-span-1"
                />
                <button
                  type="submit"
                  className="rounded-md bg-sky-700 px-4 py-1.5 text-sm font-medium text-white hover:bg-sky-800"
                >
                  Open Ticket
                </button>
              </form>
            )}
            {supportTickets.length === 0 ? (
              <p className="text-sm text-slate-500">No support tickets yet.</p>
            ) : (
              <div className="overflow-x-auto">
                <table className="min-w-full divide-y divide-slate-200 text-sm">
                  <thead>
                    <tr className="text-left text-slate-500">
                      <th className="py-2 pr-4">Ticket #</th>
                      <th className="py-2 pr-4">Category</th>
                      <th className="py-2 pr-4">Priority</th>
                      <th className="py-2 pr-4">Status</th>
                      <th className="py-2 pr-4">Subject</th>
                      <th className="py-2">Action</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {supportTickets.map((ticket) => (
                      <tr key={ticket.id}>
                        <td className="py-2 pr-4 font-medium text-slate-900">{ticket.ticketNumber}</td>
                        <td className="py-2 pr-4">{ticket.category}</td>
                        <td className="py-2 pr-4">{ticket.priority}</td>
                        <td className="py-2 pr-4">{ticket.status}</td>
                        <td className="py-2 pr-4">{ticket.subject}</td>
                        <td className="py-2">
                          <button
                            type="button"
                            onClick={() => void handleViewSupportTicket(ticket.id)}
                            className="text-sky-700 hover:underline"
                          >
                            View details
                          </button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>

          {selectedSupportTicket && (
            <section className="rounded-lg border border-sky-200 bg-sky-50/40 p-4 space-y-3">
              <div className="flex items-center justify-between">
                <h3 className="text-base font-semibold text-slate-900">
                  Ticket {selectedSupportTicket.ticketNumber}
                </h3>
                <button
                  type="button"
                  onClick={() => setSelectedSupportTicket(null)}
                  className="text-xs text-slate-600 hover:underline"
                >
                  Close
                </button>
              </div>
              <div className="text-sm text-slate-700 space-y-1">
                <p>
                  <span className="text-slate-500">Status:</span> {selectedSupportTicket.status} ·{" "}
                  <span className="text-slate-500">Priority:</span> {selectedSupportTicket.priority}
                </p>
                <p>
                  <span className="text-slate-500">Subject:</span> {selectedSupportTicket.subject}
                </p>
                <p>{selectedSupportTicket.description}</p>
                {selectedSupportTicket.slaResponseDueAt && (
                  <p className="text-xs text-slate-500">
                    Response due: {selectedSupportTicket.slaResponseDueAt}
                    {selectedSupportTicket.firstRespondedAt
                      ? ` · First response: ${selectedSupportTicket.firstRespondedAt}`
                      : ""}
                  </p>
                )}
              </div>
            </section>
          )}
        </>
      )}
    </div>
  );
}
