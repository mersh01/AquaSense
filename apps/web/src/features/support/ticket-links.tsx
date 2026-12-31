"use client";

import { DetailDrawer, ErrorAlert, LoadingState, SearchableSelect, SuccessBanner } from "@/components/shared";
import { listInvoices } from "@/lib/api/billing";
import { listDevices } from "@/lib/api/devices";
import { listWorkOrders } from "@/lib/api/maintenance";
import { addSupportTicketLink, listSupportTicketLinks, removeSupportTicketLink } from "@/lib/api/support";
import { formatDateTime } from "@/lib/utils";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import { useState } from "react";
import { z } from "zod";

const targets: Record<string, string> = {
  INVOICE: "/admin/billing/invoices", DEVICE: "/admin/devices", WORK_ORDER: "/admin/maintenance/work-orders",
};
const linkSchema = z.object({
  linkType: z.enum(["INVOICE", "DEVICE", "WORK_ORDER"]),
  linkedEntityId: z.string().trim().pipe(z.guid("Select a record.")),
});

export function TicketLinks({ tenantId, ticketId, manage }: {
  tenantId: string; ticketId: string; manage: boolean;
}) {
  const [selected, setSelected] = useState<string | null>(null);
  const [linkType, setLinkType] = useState<"INVOICE" | "DEVICE" | "WORK_ORDER">("INVOICE");
  const [linkedEntityId, setLinkedEntityId] = useState("");
  const [search, setSearch] = useState("");
  const [selectedOption, setSelectedOption] = useState<{ value: string; label: string; description?: string } | null>(null);
  const client = useQueryClient();
  const queryKey = ["support", tenantId, ticketId, "links"];
  const links = useQuery({ queryKey, queryFn: () => listSupportTicketLinks(tenantId, ticketId) });
  const invoices = useQuery({
    queryKey: ["finance", tenantId, "ticket-link-invoices", search],
    queryFn: () => listInvoices(tenantId, { size: 50, q: search }),
    enabled: manage && linkType === "INVOICE",
  });
  const devices = useQuery({
    queryKey: ["devices", tenantId, "ticket-link", search],
    queryFn: () => listDevices(tenantId, 0, 50, search),
    enabled: manage && linkType === "DEVICE",
  });
  const workOrders = useQuery({
    queryKey: ["maintenance", tenantId, "ticket-link", search],
    queryFn: () => listWorkOrders(tenantId, 0, 50, search),
    enabled: manage && linkType === "WORK_ORDER",
  });
  const options = linkType === "INVOICE"
    ? (invoices.data?.content ?? []).map((item) => ({ value: item.id, label: item.invoiceNumber, description: item.status }))
    : linkType === "DEVICE"
      ? (devices.data?.content ?? []).map((item) => ({ value: item.id, label: item.serialNumber, description: item.status }))
      : (workOrders.data?.content ?? []).map((item) => ({
        value: item.id, label: item.number || item.notes || item.status, description: item.status,
      }));
  const picker = linkType === "INVOICE" ? invoices : linkType === "DEVICE" ? devices : workOrders;
  const link = links.data?.find((row) => row.id === selected && row.targetAccessible);
  const add = useMutation({
    mutationFn: ({ linkType: type, linkedEntityId: id }: z.infer<typeof linkSchema>) =>
      addSupportTicketLink(tenantId, ticketId, type, id),
    onSuccess: () => {
      setLinkedEntityId("");
      return client.invalidateQueries({ queryKey });
    },
  });
  const remove = useMutation({
    mutationFn: (linkId: string) => removeSupportTicketLink(tenantId, ticketId, linkId),
    onSuccess: () => {
      setSelected(null);
      return client.invalidateQueries({ queryKey });
    },
  });
  return (
    <section className="panel space-y-3">
      <h2 className="font-semibold">Related records</h2>
      {links.error ? <ErrorAlert message={links.error.message} onRetry={() => void links.refetch()} />
        : links.isPending ? <LoadingState /> : links.data.length === 0 ? (
          <p className="text-sm text-slate-600">No linked records.</p>
        ) : (
          <ul className="space-y-2 text-sm">
            {links.data.map((row) => (
              <li key={row.id} className="flex flex-wrap items-center gap-2">
                {row.targetAccessible ? (
                  <button className="control" onClick={() => setSelected(row.id)}>
                    {row.linkType} · {row.displayLabel ?? "View record"}
                  </button>
                ) : `${row.linkType} (restricted)`}
                {manage && (
                  <button className="text-rose-700 hover:underline" disabled={remove.isPending}
                    onClick={() => remove.mutate(row.id)}>Remove</button>
                )}
              </li>
            ))}
          </ul>
        )}
      {link && !links.error && (
        <DetailDrawer open title={link.displayLabel ?? link.linkType} subtitle={link.linkType} onClose={() => setSelected(null)}>
          <p className="mb-4 text-sm">Linked {formatDateTime(link.createdAt)}</p>
          {link.linkedEntityId && targets[link.linkType] && (
            <Link className="control" href={`${targets[link.linkType]}/${encodeURIComponent(link.linkedEntityId)}`}>Open record</Link>
          )}
        </DetailDrawer>
      )}
      {manage && (
        <>
          <ErrorAlert message={add.error?.message ?? remove.error?.message} />
          <SuccessBanner message={add.isSuccess ? "Record linked." : remove.isSuccess ? "Link removed." : null} />
          <label className="block text-sm">Record type
            <select className="control mt-1 w-full" value={linkType} onChange={(event) => {
              setLinkType(event.target.value as typeof linkType);
              setLinkedEntityId("");
              setSelectedOption(null);
              setSearch("");
            }}>
              <option value="INVOICE">Invoice</option>
              <option value="DEVICE">Device</option>
              <option value="WORK_ORDER">Work order</option>
            </select>
          </label>
          <div className="text-sm">
            <span>Record</span>
            <SearchableSelect value={linkedEntityId || null} placeholder="Select a record" options={options}
              searchPlaceholder="Search records" onSearch={setSearch} loading={picker.isFetching}
              error={picker.error?.message} selectedOption={selectedOption} emptyMessage="No records match"
              onChange={(id) => {
                setLinkedEntityId(id ?? "");
                setSelectedOption(id ? options.find((option) => option.value === id) ?? selectedOption : null);
              }} />
          </div>
          <button className="control" disabled={add.isPending || !linkedEntityId} onClick={() => {
            const parsed = linkSchema.safeParse({ linkType, linkedEntityId });
            if (parsed.success) add.mutate(parsed.data);
          }}>Add link</button>
        </>
      )}
    </section>
  );
}
