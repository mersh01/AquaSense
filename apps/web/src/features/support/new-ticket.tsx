import { DetailDrawer, DynamicForm, ErrorAlert, OrganizationSelector, SearchableSelect } from "@/components/shared";
import { listConnections } from "@/lib/api/connections";
import { listCustomers } from "@/lib/api/customers";
import { listOrganizationUnits } from "@/lib/api/organization";
import { createSupportTicket, type SupportTicket } from "@/lib/api/support";
import { useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { z } from "zod";

const ticketSchema = z.object({
  category: z.string().trim().min(1).max(100),
  priority: z.enum(["LOW", "NORMAL", "HIGH", "URGENT"]),
  subject: z.string().trim().min(1).max(200),
  description: z.string().trim().min(1),
});

export function NewTicket({ tenantId, onCreated, onClose }: {
  tenantId: string;
  onCreated: (ticket: SupportTicket) => void;
  onClose: () => void;
}) {
  const { can } = useTenantPermissions(tenantId);
  const client = useQueryClient();
  const [search, setSearch] = useState("");
  const [customer, setCustomer] = useState<string | null>(null);
  const [connection, setConnection] = useState<string | null>(null);
  const [unit, setUnit] = useState<string | null>(null);
  const customers = useQuery({
    queryKey: ["support-customers", tenantId, search],
    queryFn: () => listCustomers(tenantId, 0, 50, search),
    enabled: can(Permission.customerRead),
  });
  const connections = useQuery({
    queryKey: ["support-connections", tenantId, customer],
    queryFn: () => listConnections(tenantId, 0, 50, { customerId: customer! }),
    enabled: Boolean(customer) && can(Permission.connectionRead),
  });
  const units = useQuery({
    queryKey: ["organization-units", tenantId],
    queryFn: () => listOrganizationUnits(tenantId),
    enabled: can(Permission.organizationRead),
  });
  function changeCustomer(id: string | null) {
    setCustomer(id);
    setConnection(null);
    setUnit(null);
  }
  const create = useMutation({
    mutationFn: (values: z.infer<typeof ticketSchema>) => {
      if (!customer || (!connection && !unit)) throw new Error("Choose a customer and a connection or organization.");
      return createSupportTicket(tenantId, {
        ...values, customerId: customer, serviceConnectionId: connection ?? undefined,
        organizationUnitId: connection ? undefined : unit ?? undefined,
      });
    },
    onSuccess: (ticket) => {
      void client.invalidateQueries({ queryKey: ["support", tenantId] });
      onCreated(ticket);
    },
  });
  const canSelect = can(Permission.customerRead) && (can(Permission.connectionRead) || can(Permission.organizationRead));
  const form = (
    <div className="space-y-4">
      <ErrorAlert message={customers.error?.message} />
      <input type="search" aria-label="Find customers" placeholder="Find customers by name or number"
        className="control w-full" value={search} disabled={create.isPending}
        onChange={(e) => { changeCustomer(null); setSearch(e.target.value); }} />
      <SearchableSelect value={customer} onChange={changeCustomer} disabled={create.isPending}
        placeholder={customers.isLoading ? "Loading customers…" : "Choose customer"}
        options={(customers.data?.content ?? []).map((c) => ({ value: c.id, label: `${c.customerNumber} · ${c.fullName}` }))} />
      {customer && can(Permission.connectionRead) && (
        <>
          <ErrorAlert message={connections.error?.message} />
          <SearchableSelect value={connection} disabled={create.isPending} placeholder="Choose connection"
            onChange={(id) => { setConnection(id); setUnit(null); }}
            options={(connections.data?.content ?? []).filter((c) => c.customerId === customer)
              .map((c) => ({ value: c.id, label: c.connectionNumber, description: c.serviceAddress ?? undefined }))} />
        </>
      )}
      {customer && !connection && can(Permission.organizationRead) && (
        <>
          <ErrorAlert message={units.error?.message} />
          <label className="block text-sm">Organization if no connection
            <OrganizationSelector units={units.data ?? []} value={unit} onChange={setUnit} disabled={create.isPending} />
          </label>
        </>
      )}
      <ErrorAlert message={create.error?.message} />
      <DynamicForm schema={ticketSchema} busy={create.isPending} onSubmit={(values) => create.mutate(values)}
        defaultValues={{ category: "BILLING", priority: "NORMAL" }} submitLabel="Create ticket"
        fields={[
          { name: "category", type: "text", label: "Category" },
          { name: "priority", type: "select", label: "Priority", options: ticketSchema.shape.priority.options.map((value) => ({ value, label: value })) },
          { name: "subject", type: "text", label: "Subject", colSpan: 2 },
          { name: "description", type: "textarea", label: "Description", colSpan: 2 },
        ]} />
    </div>
  );
  return (
    <DetailDrawer title="New ticket" open onClose={() => { if (!create.isPending) onClose(); }}>
      {canSelect ? form : <ErrorAlert message="Ticket creation needs access to customers and either connections or organization units." />}
    </DetailDrawer>
  );
}
