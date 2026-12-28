"use client";

import { CustomerSelect, DynamicForm, ErrorAlert, OrganizationSelector, SuccessBanner } from "@/components/shared";
import { createConnection } from "@/lib/api/connections";
import { listCustomerAccounts } from "@/lib/api/customers";
import { listOrganizationUnits } from "@/lib/api/organization";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { z } from "zod";

const schema = z.object({
  connectionNumber: z.string().trim().min(1, "Enter a connection number").max(100),
  serviceType: z.enum(["POTABLE_WATER", "SEWER", "COMBINED"]),
  serviceAddress: z.string().trim().max(2000),
  serviceLatitude: z.number().min(-90).max(90).or(z.nan()),
  serviceLongitude: z.number().min(-180).max(180).or(z.nan()),
}).refine((value) => Number.isNaN(value.serviceLatitude) === Number.isNaN(value.serviceLongitude), {
  path: ["serviceLongitude"], message: "Provide both latitude and longitude, or leave both empty.",
});

export function ConnectionRegistration({ tenantId, readCustomers, readUnits }: {
  tenantId: string; readCustomers: boolean; readUnits: boolean;
}) {
  const client = useQueryClient();
  const [customerId, setCustomerId] = useState("");
  const [account, setAccount] = useState("");
  const [unit, setUnit] = useState("");
  const [revision, setRevision] = useState(0);
  const units = useQuery({
    queryKey: ["organization-units", tenantId],
    queryFn: () => listOrganizationUnits(tenantId),
    enabled: readUnits,
  });
  const accounts = useQuery({
    queryKey: ["accounts", tenantId, customerId],
    queryFn: () => listCustomerAccounts(tenantId, customerId),
    enabled: readCustomers && z.guid().safeParse(customerId).success,
  });
  const options = accounts.data ?? [];
  const accountId = options.length === 1 ? options[0].id : account;
  const registration = useMutation({
    mutationFn: (input: z.infer<typeof schema>) => {
      if (![customerId, accountId, unit].every((id) => z.guid().safeParse(id).success)) {
        throw new Error("Select a customer, account and organization unit.");
      }
      if (options.length && !options.some((item) => item.id === accountId)) {
        throw new Error("Select an account for this customer.");
      }
      const located = Number.isFinite(input.serviceLatitude);
      return createConnection(tenantId, {
        ...input, customerId, accountId, organizationUnitId: unit,
        serviceAddress: input.serviceAddress || undefined,
        serviceLatitude: located ? input.serviceLatitude : undefined,
        serviceLongitude: located ? input.serviceLongitude : undefined,
        serviceLocationSource: located ? "REGISTRATION" : undefined,
      });
    },
    onSuccess: () => {
      setRevision((n) => n + 1);
      return client.invalidateQueries({ queryKey: ["connections", tenantId] });
    },
  });
  const input = "mt-1 block w-full rounded-md border border-slate-300 px-3 py-2";
  return (
    <section className="panel space-y-4 text-sm">
      <h2 className="text-base font-semibold">New service connection</h2>
      <SuccessBanner message={registration.data && `Registered ${registration.data.connectionNumber}.`} />
      <ErrorAlert message={(accounts.error ?? units.error ?? registration.error)?.message} />
      {!readCustomers || !readUnits ? (
        <p>Customer and organization lists are required to register a connection.</p>
      ) : (
        <fieldset disabled={registration.isPending} className="space-y-3">
          <div className="grid gap-3 md:grid-cols-3">
            <CustomerSelect tenantId={tenantId} value={customerId} onChange={(id) => { setCustomerId(id); setAccount(""); }} />
            <label>Account
              <select className={input} value={accountId} disabled={!customerId || accounts.isLoading}
                onChange={(event) => setAccount(event.target.value)}>
                <option value="">{accounts.isLoading ? "Loading accounts…" : "Select account"}</option>
                {options.map((item) => <option value={item.id} key={item.id}>{item.accountNumber}</option>)}
              </select>
            </label>
            <label>Organization unit
              {units.data?.length ? <OrganizationSelector units={units.data} value={unit} onChange={(id) => setUnit(id ?? "")} />
                : <p className="mt-2 text-slate-600">{units.isLoading ? "Loading units…" : "No organization units available."}</p>}
            </label>
          </div>
        </fieldset>
      )}
      <DynamicForm key={revision} schema={schema} defaultValues={{ serviceType: "POTABLE_WATER" }}
        submitLabel="Register connection" busy={registration.isPending} onSubmit={(values) => registration.mutate(values)}
        fields={[
          { name: "connectionNumber", label: "Connection number", type: "text" },
          { name: "serviceType", label: "Service type", type: "select", options: [
            { value: "POTABLE_WATER", label: "Potable water" }, { value: "SEWER", label: "Sewer" }, { value: "COMBINED", label: "Combined" },
          ] },
          { name: "serviceAddress", type: "text", label: "Service address (optional)", colSpan: 2 },
          { name: "serviceLatitude", type: "number", label: "Latitude (optional)", step: "any", min: -90, max: 90 },
          { name: "serviceLongitude", type: "number", label: "Longitude (optional)", step: "any", min: -180, max: 180 },
        ]} />
    </section>
  );
}
