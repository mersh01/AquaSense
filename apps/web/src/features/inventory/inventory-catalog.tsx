"use client";

import {
  DynamicForm, EmptyState, ErrorAlert, LoadingState, OrganizationSelector, SuccessBanner,
} from "@/components/shared";
import { createInventoryItem, createStockLocation } from "@/lib/api/inventory";
import { listOrganizationUnits } from "@/lib/api/organization";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { z } from "zod";
import { stockQuantity } from "./stock-quantity";

const itemSchema = z.object({
  itemCode: z.string().trim().min(1, "Enter an item code").max(100),
  name: z.string().trim().min(1, "Enter a name").max(200),
  category: z.string().trim().min(1, "Enter a category").max(100),
  unitOfMeasure: z.string().trim().min(1, "Enter a unit").max(30),
  tracksSerial: z.boolean(),
  minimumStock: z.union([stockQuantity, z.literal("")]).optional(),
});

const locationSchema = z.object({
  name: z.string().trim().min(1, "Enter a name").max(150),
  code: z.string().trim().min(1, "Enter a code").max(100),
});

export function ItemRegistration({ tenantId }: { tenantId: string }) {
  const client = useQueryClient();
  const [revision, setRevision] = useState(0);
  const create = useMutation({
    mutationFn: (input: z.infer<typeof itemSchema>) => createInventoryItem(tenantId, {
      itemCode: input.itemCode,
      name: input.name,
      category: input.category,
      unitOfMeasure: input.unitOfMeasure,
      tracksSerial: input.tracksSerial,
      minimumStock: input.minimumStock || undefined,
    }),
    onSuccess: () => {
      setRevision((value) => value + 1);
      return Promise.all([
        client.invalidateQueries({ queryKey: ["inventory", tenantId, "items"] }),
        client.invalidateQueries({ queryKey: ["inventory-options", tenantId] }),
      ]);
    },
  });
  return (
    <section className="panel space-y-3">
      <h2 className="font-semibold">New item</h2>
      <p className="text-sm text-slate-600">
        Meters and individual units: turn on <strong>Track by serial number</strong>, then receive each serial under Stock operations.
      </p>
      <SuccessBanner message={create.data && `Added ${create.data.name} (${create.data.itemCode}).`} />
      <ErrorAlert message={create.error?.message} />
      <DynamicForm key={revision} schema={itemSchema} defaultValues={{ tracksSerial: false, minimumStock: "" }}
        busy={create.isPending} submitLabel="Create item" onSubmit={(values) => create.mutate(values)}
        fields={[
          { name: "itemCode", label: "Item code", type: "text" },
          { name: "name", label: "Name", type: "text" },
          { name: "category", label: "Category", type: "text" },
          { name: "unitOfMeasure", label: "Unit of measure", type: "text" },
          { name: "minimumStock", label: "Minimum stock (optional)", type: "text" },
          { name: "tracksSerial", label: "Track by serial number", type: "checkbox", colSpan: 2 },
        ]} />
    </section>
  );
}

export function LocationRegistration({ tenantId }: { tenantId: string }) {
  const client = useQueryClient();
  const [unit, setUnit] = useState("");
  const [revision, setRevision] = useState(0);
  const units = useQuery({
    queryKey: ["organization-units", tenantId],
    queryFn: () => listOrganizationUnits(tenantId),
  });
  const create = useMutation({
    mutationFn: (input: z.infer<typeof locationSchema>) => {
      if (!z.guid().safeParse(unit).success) throw new Error("Choose an organization unit.");
      return createStockLocation(tenantId, { organizationUnitId: unit, ...input });
    },
    onSuccess: () => {
      setRevision((value) => value + 1);
      return Promise.all([
        client.invalidateQueries({ queryKey: ["inventory", tenantId, "locations"] }),
        client.invalidateQueries({ queryKey: ["inventory-options", tenantId] }),
      ]);
    },
  });
  return (
    <section className="panel space-y-3">
      <h2 className="font-semibold">New stock location</h2>
      <SuccessBanner message={create.data && `Added ${create.data.name}.`} />
      <ErrorAlert message={units.error?.message} onRetry={() => void units.refetch()} />
      <ErrorAlert message={create.error?.message} />
      {units.isPending && <LoadingState />}
      {!units.isPending && !units.data?.length && (
        <EmptyState title="No organization units" description="Create an organization unit before adding stock locations." />
      )}
      {units.data?.length ? (
        <>
          <label className="block space-y-1 text-sm">
            <span>Organization unit</span>
            <OrganizationSelector units={units.data} value={unit || null} disabled={create.isPending}
              onChange={(id) => setUnit(id ?? "")} />
          </label>
          <DynamicForm key={`${revision}-${unit}`} schema={locationSchema}
            busy={create.isPending} submitLabel="Create location"
            onSubmit={(values) => create.mutate(values)}
            fields={[
              { name: "code", label: "Location code", type: "text" },
              { name: "name", label: "Name", type: "text" },
            ]} />
        </>
      ) : null}
    </section>
  );
}