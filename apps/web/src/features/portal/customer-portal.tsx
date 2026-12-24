import { EmptyState, ErrorAlert, LoadingState, StatusBadge } from "@/components/shared";
import { getPortalAccount, portalPermissions as permissions } from "@/lib/api/portal";
import { useTenantPermissions } from "@/lib/hooks/use-tenant";
import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { Consumption } from "./consumption";
import { PortalContactForm } from "./contact-form";
import { Invoices, ServiceRequests, SupportTickets } from "./records";
import { PortalWorkReviews } from "./work-reviews";

export function CustomerPortal({ tenantId }: { tenantId: string }) {
  const { can, canAny } = useTenantPermissions(tenantId);
  const [connectionId, setConnectionId] = useState("");
  const account = useQuery({
    queryKey: ["portal", tenantId, "account"],
    queryFn: () => getPortalAccount(tenantId),
    enabled: can(permissions.account),
    retry: false,
    gcTime: 0,
  });

  if (!canAny(...Object.values(permissions))) {
    return <EmptyState title="Customer portal access unavailable" description="Check your tenant selection or contact your utility." />;
  }

  // Disabled queries can still have cached data. Only use a current, permitted account.
  const overview = can(permissions.account) && account.isSuccess ? account.data : undefined;
  const connections = overview?.connections ?? [];
  const selected = connections.find((item) => item.id === connectionId) ?? connections[0];

  return (
    <>
      {can(permissions.account) ? (
        <section className="panel space-y-4">
          <h2 className="text-lg font-semibold">Account overview</h2>
          {account.isPending && <LoadingState label="Loading your account…" />}
          {account.isError && (
            <ErrorAlert
              message="Unable to load your account. Check that your profile is linked to a customer at this utility."
              onRetry={() => void account.refetch()}
            />
          )}
          {overview && (
            <div className="grid gap-4 text-sm sm:grid-cols-2 lg:grid-cols-3">
              <div className="space-y-1 break-words">
                <p className="font-semibold">{overview.customer.fullName}</p>
                <p className="text-slate-600">Customer {overview.customer.customerNumber}</p>
                <StatusBadge status={overview.customer.status} />
              </div>
              <div className="space-y-2">
                <h3 className="font-medium">Accounts</h3>
                {!overview.accounts.length && <p>No accounts linked.</p>}
                {overview.accounts.map((item) => (
                  <div key={item.id} className="flex flex-wrap items-center gap-2">
                    {item.accountNumber} <StatusBadge status={item.status} />
                  </div>
                ))}
              </div>
              {selected ? (
                <label className="min-w-0 space-y-1 font-medium">
                  <span>Service connection</span>
                  <select className="control w-full" value={selected.id} onChange={(event) => setConnectionId(event.target.value)}>
                    {connections.map((item) => (
                      <option key={item.id} value={item.id}>{item.connectionNumber} ({item.status})</option>
                    ))}
                  </select>
                  <span className="block text-xs font-normal text-slate-600">Used for consumption and new requests or tickets.</span>
                </label>
              ) : <EmptyState title="No service connections linked" />}
            </div>
          )}
          {overview && can(permissions.contact) && <PortalContactForm tenantId={tenantId} customer={overview.customer} />}
        </section>
      ) : canAny(permissions.consumption, permissions.submitRequest, permissions.openTicket) && (
        <EmptyState title="Account access required to select a service connection" />
      )}
      {selected && can(permissions.consumption) && <Consumption tenantId={tenantId} connectionId={selected.id} />}
      {can(permissions.invoices) && <Invoices tenantId={tenantId} />}
      {can(permissions.submitRequest) && <PortalWorkReviews tenantId={tenantId} />}
      {(can(permissions.requests) || (selected && can(permissions.submitRequest))) && (
        <ServiceRequests
          tenantId={tenantId}
          readable={can(permissions.requests)}
          connection={can(permissions.submitRequest) ? selected : undefined}
        />
      )}
      {(can(permissions.tickets) || (selected && can(permissions.openTicket))) && (
        <SupportTickets
          tenantId={tenantId}
          readable={can(permissions.tickets)}
          connection={can(permissions.openTicket) ? selected : undefined}
        />
      )}
    </>
  );
}
