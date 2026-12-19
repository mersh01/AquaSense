"use client";

import { DynamicForm, ErrorAlert, OrganizationSelector, SuccessBanner } from "@/components/shared";
import { createConnection } from "@/lib/api/connections";
import { listCustomerAccounts, listCustomers } from "@/lib/api/customers";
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
  const [search, setSearch] = useState("");
  const [customerId, setCustomerId] = useState("");
  const [account, setAccount] = useState("");
  const [pickFirst, setPickFirst] = useState(false);
  const [unit, setUnit] = useState("");
  const [revision, setRevision] = useState(0);
  const customers = useQuery({
    queryKey: ["customers", tenantId, "connection-picker", search],
    queryFn: () => listCustomers(tenantId, 0, 50, search),
    enabled: readCustomers,
  });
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
  const options = readCustomers ? accounts.data ?? [] : [];
  const accountId = options.length === 1 || pickFirst ? options[0]?.id ?? "" : account;
  function chooseCustomer(id: string, first = false) {
    setCustomerId(id);
    setAccount("");
    setPickFirst(first);
  }
  const registration = useMutation({
    mutationFn: (input: z.infer<typeof schema>) => {
      if (![customerId, accountId, unit].every((id) => z.guid().safeParse(id).success)) {
        throw new Error("Select a customer, account and organization unit or enter valid IDs.");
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
  const hits = readCustomers ? customers.data?.content : undefined;
  const orgs = readUnits ? units.data : undefined;
  return (
    <section className="panel space-y-4 text-sm">
      <h2 className="text-base font-semibold">New service connection</h2>
      <SuccessBanner message={registration.data && `Registered ${registration.data.connectionNumber}.`} />
      <ErrorAlert message={(customers.error ?? accounts.error ?? units.error ?? registration.error)?.message} />
      <fieldset disabled={registration.isPending} className="space-y-3">
        {readCustomers && <form className="flex flex-wrap items-end gap-2" onSubmit={(event) => {
          event.preventDefault();
          setSearch(String(new FormData(event.currentTarget).get("search")).trim());
          chooseCustomer("");
        }}>
          <label>Search customers<input className={input} type="search" name="search" placeholder="Name or number" /></label>
          <button className="rounded-md border px-3 py-2">Search</button>
          {hits?.length && orgs?.length ? <button type="button" className="px-2 py-2 text-sky-800 hover:underline"
            onClick={() => { chooseCustomer(hits[0].id, true); setUnit(orgs[0].id); }}>
            Use first customer, account and unit
          </button> : null}
        </form>}
        <div className="grid gap-3 md:grid-cols-3">
          <label>Customer
            {hits?.length ? <select className={input} value={customerId} onChange={(event) => chooseCustomer(event.target.value)}>
              <option value="">Select customer</option>
              {hits.map((item) => <option value={item.id} key={item.id}>{item.customerNumber} — {item.fullName}</option>)}
            </select> : <input disabled={customers.isLoading} className={input} placeholder="Customer UUID" value={customerId}
              onChange={(event) => chooseCustomer(event.target.value.trim())} />}
          </label>
          <label>Account
            {options.length ? <select className={input} value={accountId} onChange={(event) => { setPickFirst(false); setAccount(event.target.value); }}>
              {options.length > 1 && <option value="">Select account</option>}
              {options.map((item) => <option value={item.id} key={item.id}>{item.accountNumber}</option>)}
            </select> : <input className={input} disabled={!customerId || accounts.isLoading} placeholder="Account UUID" value={account}
              onChange={(event) => { setPickFirst(false); setAccount(event.target.value.trim()); }} />}
          </label>
          <label>Organization unit
            {orgs?.length ? <OrganizationSelector units={orgs} value={unit} onChange={(id) => setUnit(id ?? "")} />
              : <input disabled={units.isLoading} className={input} placeholder="Organization unit UUID" value={unit} onChange={(e) => setUnit(e.target.value.trim())} />}
          </label>
        </div>
      </fieldset>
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
