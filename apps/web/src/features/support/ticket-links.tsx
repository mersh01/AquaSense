import { DetailDrawer, DynamicForm, ErrorAlert, LoadingState, SuccessBanner } from "@/components/shared";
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
  linkedEntityId: z.string().trim().pipe(z.guid("Enter the record UUID.")),
});

export function TicketLinks({ tenantId, ticketId, manage }: {
  tenantId: string; ticketId: string; manage: boolean;
}) {
  const [selected, setSelected] = useState<string | null>(null);
  const client = useQueryClient();
  const queryKey = ["support", tenantId, ticketId, "links"];
  const links = useQuery({ queryKey, queryFn: () => listSupportTicketLinks(tenantId, ticketId) });
  const link = links.data?.find((row) => row.id === selected && row.targetAccessible);
  const add = useMutation({
    mutationFn: ({ linkType, linkedEntityId }: z.infer<typeof linkSchema>) =>
      addSupportTicketLink(tenantId, ticketId, linkType, linkedEntityId),
    onSuccess: () => client.invalidateQueries({ queryKey }),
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
          <DynamicForm key={add.data?.id} schema={linkSchema} submitLabel="Add link" busy={add.isPending}
            onSubmit={(values) => add.mutate(values)} fields={[
              { name: "linkType", type: "select", label: "Record type",
                options: linkSchema.shape.linkType.options.map((value) => ({ value, label: value.replace("_", " ") })) },
              { name: "linkedEntityId", type: "text", label: "Linked entity UUID" },
            ]} />
        </>
      )}
    </section>
  );
}
