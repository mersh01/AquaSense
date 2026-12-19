"use client";

import { DynamicForm, ErrorAlert, SuccessBanner } from "@/components/shared";
import {
  createCustomer,
  downloadCustomerImportCsvTemplate,
  importCustomers,
  importCustomersCsv,
} from "@/lib/api/customers";
import { ApiError } from "@/lib/api/http";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { z } from "zod";

const customerTypes = ["INDIVIDUAL", "BUSINESS", "INSTITUTION", "GOVERNMENT"] as const;
const customerSchema = z.object({
  customerNumber: z.string().trim().min(1, "Enter a customer number").max(100),
  fullName: z.string().trim().min(1, "Enter a full name").max(200),
  customerType: z.enum(customerTypes),
  phone: z.string().trim().max(30).optional(),
  email: z.string().trim().max(255).email().or(z.literal("")).optional(),
  address: z.string().trim().max(2000).optional(),
});
const batchSchema = z.object({
  rows: z.array(customerSchema.extend({
    phone: customerSchema.shape.phone.nullish(),
    email: customerSchema.shape.email.nullish(),
    address: customerSchema.shape.address.nullish(),
    connection: z.object({
      connectionNumber: z.string().trim().min(1).max(100),
      organizationUnitId: z.guid(),
      serviceType: z.enum(["POTABLE_WATER", "SEWER", "COMBINED"]),
      serviceAddress: z.string().max(2000).nullish(),
      serviceLatitude: z.number().min(-90).max(90).nullish(),
      serviceLongitude: z.number().min(-180).max(180).nullish(),
      serviceLocationSource: z.string().max(50).nullish(),
      serviceLocationAccuracyMeters: z.number().nullish(),
    }).nullish(),
  })).min(1).max(200),
});

export function CustomerRegistration({ tenantId }: { tenantId: string }) {
  const client = useQueryClient();
  const [revision, setRevision] = useState(0);
  const registration = useMutation({
    mutationFn: (input: z.infer<typeof customerSchema>) => createCustomer(tenantId, {
      ...input, phone: input.phone || undefined, email: input.email || undefined, address: input.address || undefined,
    }),
    onSuccess: () => {
      setRevision((value) => value + 1);
      return client.invalidateQueries({ queryKey: ["customers", tenantId] });
    },
  });
  return (
    <section className="space-y-3 rounded-lg border bg-white p-4">
      <h2 className="font-medium">New customer</h2>
      <SuccessBanner message={registration.data && `Registered ${registration.data.fullName}.`} />
      <ErrorAlert message={registration.error?.message} />
      <DynamicForm key={revision} schema={customerSchema} defaultValues={{ customerType: "INDIVIDUAL" }}
        onSubmit={(values) => registration.mutate(values)} submitLabel="Register customer" busy={registration.isPending}
        fields={[
          { name: "customerNumber", label: "Customer number", type: "text" },
          { name: "fullName", label: "Full name", type: "text" },
          { name: "customerType", label: "Customer type", type: "select", colSpan: 2,
            options: customerTypes.map((value) => ({ value, label: value[0] + value.slice(1).toLowerCase() })) },
          { name: "phone", label: "Phone (optional)", type: "text" },
          { name: "email", label: "Email (optional)", type: "text" },
          { name: "address", label: "Address (optional)", type: "textarea", colSpan: 2 },
        ]} />
    </section>
  );
}

export function CustomerImport({ tenantId, canCreateConnection }: { tenantId: string; canCreateConnection: boolean }) {
  const client = useQueryClient();
  const [json, setJson] = useState("");
  const batch = useMutation({
    mutationFn: async (source: string | File) => {
      // CSV imports take the raw body, not a URI from the evidence storage API.
      if (typeof source !== "string") return importCustomersCsv(tenantId, await source.text());
      const result = batchSchema.safeParse(JSON.parse(source));
      if (!result.success) {
        const issue = result.error.issues[0];
        throw new Error(`${issue.path.join(".")}: ${issue.message}`);
      }
      if (!canCreateConnection && result.data.rows.some((row) => row.connection)) {
        throw new Error("Remove service connections from this batch or ask for connection creation access.");
      }
      return importCustomers(tenantId, result.data.rows);
    },
    onSuccess: (result) => {
      if (result.successes.some((row) => row.serviceConnectionId)) {
        void client.invalidateQueries({ queryKey: ["connections", tenantId] });
      }
      return client.invalidateQueries({ queryKey: ["customers", tenantId] });
    },
  });
  const result = batch.data;
  return (
    <section className="space-y-3 rounded-lg border bg-white p-4 text-sm">
      <h2 className="text-base font-medium">Batch import</h2>
      <p className="text-slate-600">Import up to 200 rows. {canCreateConnection
        ? "Each optional connection needs an organization unit ID."
        : "Your access allows customer-only imports. Omit service connection details."}</p>
      <label className="block">Customer JSON
        <textarea className="mt-1 min-h-28 w-full rounded-md border p-2 font-mono text-xs"
          placeholder={'{"rows":[{"customerNumber":"…","customerType":"INDIVIDUAL","fullName":"…"}]}'}
          value={json} onChange={(event) => setJson(event.target.value)} spellCheck={false} disabled={batch.isPending} />
      </label>
      <button type="button" className="rounded-md bg-sky-700 px-3 py-2 text-white disabled:opacity-50"
        disabled={batch.isPending || !json.trim()} onClick={() => batch.mutate(json)}>Run JSON import</button>
      <div className="space-y-2 border-t pt-3">
        <button type="button" className="text-sky-800 hover:underline"
          onClick={() => downloadCustomerImportCsvTemplate(canCreateConnection)}>Download CSV template</button>
        <p className="text-xs text-slate-600">Include the header row. {canCreateConnection && "Replace sample organization IDs. "}Snake case column names are also supported.</p>
        <label className="block">Import CSV on selection
          <input type="file" className="mt-1 block w-full text-xs" accept=".csv,text/csv,text/plain" disabled={batch.isPending}
            onChange={(event) => {
              const file = event.currentTarget.files?.[0];
              if (file) batch.mutate(file);
              event.currentTarget.value = "";
            }} />
        </label>
      </div>
      {batch.isPending && <p role="status">Importing…</p>}
      <ErrorAlert message={batch.error instanceof ApiError && batch.error.status === 403
        ? "Import denied. Check your customer and connection creation permissions for this utility."
        : batch.error?.message} />
      {result && <>
        <p role="status">Submitted {result.submittedCount}: {result.successCount} succeeded, {result.failedRowCount ?? result.submittedCount - result.successCount} failed.</p>
        <ul className="max-h-44 overflow-y-auto text-rose-800">
          {result.errors.map((row) => <li key={`${row.rowIndex}-${row.code}-${row.message}`}>Row {row.rowIndex + 1} ({row.code}): {row.message}</li>)}
        </ul>
      </>}
    </section>
  );
}
