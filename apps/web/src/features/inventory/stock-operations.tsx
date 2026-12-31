import { DynamicForm, ErrorAlert, SuccessBanner, type DynamicFieldConfig } from "@/components/shared";
import {
  invalidateInventoryQueries, listInventoryItems, listStockLocations, receiveSerialUnit, recordStockAdjustment, recordStockIssue, recordStockReceipt,
  recordStockTransfer, type InventoryItem, type StockLocation,
} from "@/lib/api/inventory";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { z } from "zod";
import { stockQuantity } from "./stock-quantity";

const kinds = ["Receipt", "Issue", "Transfer", "Adjustment", "Receive serial"] as const;
type Operation = typeof kinds[number];

const fields = {
  inventoryItemId: z.string().min(1, "Choose an item."),
  stockLocationId: z.string().min(1, "Choose a stock location."),
  referenceNumber: z.string().trim().max(150),
};
const serialSchema = z.object({ ...fields, serialNumber: z.string().trim().min(1).max(150) });
const quantitySchema = z.object({
  ...fields,
  quantity: stockQuantity.refine((s) => /[1-9]/.test(s), "Enter a positive quantity."),
  notes: z.string().trim().max(2000),
  destination: z.string().optional(),
  increase: z.boolean().optional(),
});

export type StockChoices = { tenantId: string; items: InventoryItem[]; locations: StockLocation[] };

export function StockOperations({ tenantId, items, locations, move, serial }: StockChoices & {
  move: boolean; serial: boolean;
}) {
  const client = useQueryClient();
  const [selected, setSelected] = useState<Operation>("Receipt");
  const [revision, setRevision] = useState(0);
  const [itemSearch, setItemSearch] = useState("");
  const [locationSearch, setLocationSearch] = useState("");
  const itemQuery = useQuery({
    queryKey: ["inventory-options", tenantId, "stock-items", itemSearch],
    queryFn: () => listInventoryItems(tenantId, 0, 50, itemSearch),
  });
  const locationQuery = useQuery({
    queryKey: ["inventory-options", tenantId, "stock-locations", locationSearch],
    queryFn: () => listStockLocations(tenantId, 0, 50, locationSearch),
  });
  const itemRows = itemQuery.data?.content.filter((item) => item.status === "ACTIVE") ?? items;
  const locationRows = locationQuery.data?.content.filter((location) => location.status === "ACTIVE") ?? locations;
  const available = kinds.filter((kind) => kind === "Receive serial"
    ? serial && itemRows.some((item) => item.tracksSerial)
    : move && itemRows.some((item) => !item.tracksSerial) && (kind !== "Transfer" || locationRows.length > 1));
  const kind = available.includes(selected) ? selected : available[0];
  const save = useMutation({
    mutationFn: async (values: z.infer<typeof serialSchema> | z.infer<typeof quantitySchema>) => {
      const { inventoryItemId, stockLocationId } = values;
      const referenceNumber = values.referenceNumber || undefined;
      if ("serialNumber" in values) {
        await receiveSerialUnit(tenantId, { inventoryItemId, stockLocationId, referenceNumber, serialNumber: values.serialNumber });
      } else {
        const body = { inventoryItemId, quantity: values.quantity, referenceNumber, notes: values.notes || undefined };
        if (kind === "Transfer") {
          if (!values.destination || values.destination === stockLocationId) throw new Error("Choose a different destination.");
          await recordStockTransfer(tenantId, { ...body, fromLocationId: stockLocationId, toLocationId: values.destination });
        } else if (kind === "Adjustment") {
          await recordStockAdjustment(tenantId, { ...body, stockLocationId, increase: Boolean(values.increase) });
        } else {
          const record = kind === "Receipt" ? recordStockReceipt : recordStockIssue;
          await record(tenantId, { ...body, stockLocationId });
        }
      }
    },
    onSuccess: () => {
      setRevision((value) => value + 1);
      return invalidateInventoryQueries(client, tenantId);
    },
  });
  if (!locationRows.length && !locationSearch) {
    return (
      <section className="panel space-y-2">
        <h2 className="font-semibold">Stock operations</h2>
        <p className="text-sm text-slate-600">Create a stock location before receiving stock or serial units.</p>
      </section>
    );
  }
  if (!kind) {
    return (
      <section className="panel space-y-2">
        <h2 className="font-semibold">Stock operations</h2>
        <p className="text-sm text-slate-600">
          For quantity items use receipt/issue (movement permission). For serial-tracked items, check
          {" "}<strong>Track by serial number</strong> when creating the item, then use <strong>Receive serial</strong> here
          (serial permission).
        </p>
      </section>
    );
  }
  const issueLocations = locationRows.filter((location) => location.locationType === "CUSTODY");
  const operationLocations = kind === "Issue" ? issueLocations : locationRows.filter((location) => location.locationType !== "CUSTODY");
  const sites = operationLocations.map((location) => ({ label: `${location.code} · ${location.name}`, value: location.id }));
  const base: DynamicFieldConfig<keyof typeof fields>[] = [
    { name: "inventoryItemId", label: "Item", type: "searchable-select", placeholder: "Choose item",
      onSearch: setItemSearch, loading: itemQuery.isFetching,
      emptyMessage: "No items match",
      options: itemRows.filter((i) => i.tracksSerial === (kind === "Receive serial"))
        .map((item) => ({ label: `${item.itemCode} · ${item.name}`, value: item.id })) },
    { name: "stockLocationId", label: kind === "Transfer" ? "From location" : "Location", type: "searchable-select",
      placeholder: "Choose a stock location", onSearch: setLocationSearch, loading: locationQuery.isFetching,
      emptyMessage: "No locations match", options: sites },
    { name: "referenceNumber", label: "Reference (optional)", type: "text" },
  ];
  const extra: DynamicFieldConfig<"destination" | "increase">[] = [];
  if (kind === "Transfer") extra.push({
    name: "destination", label: "To location", type: "searchable-select", placeholder: "Choose a stock location",
    onSearch: setLocationSearch, loading: locationQuery.isFetching, emptyMessage: "No locations match", options: sites,
  });
  if (kind === "Adjustment") extra.push({ name: "increase", label: "Increase on hand (uncheck to decrease)", type: "checkbox" });
  return (
    <section className="panel space-y-4">
      <h2 className="font-semibold">Stock operations</h2>
      <div className="flex flex-wrap gap-2">
        {available.map((op) => (
          <button key={op} className="control aria-pressed:bg-sky-100" aria-pressed={op === kind} disabled={save.isPending}
            onClick={() => { setSelected(op); save.reset(); }}>{op}</button>
        ))}
      </div>
      <ErrorAlert message={save.error?.message} />
      <SuccessBanner message={save.isSuccess ? "Stock recorded." : null} />
      {kind === "Issue" && (
        <p className="text-sm text-slate-600">
          Warehouse stock is issued through an approved material request and handover.
          {" "}Use <a className="underline" href="#material-requests">material requests</a> for store issue.
          Issue here only records quantity leaving a custody holding.
        </p>
      )}
      {kind === "Receive serial" && (
        <p className="text-sm text-slate-600">
          Serial items cannot use quantity receipt. Pick the meter/part, warehouse, enter the physical serial number,
          then confirm. The unit appears in <strong>Serialized units</strong> on the right.
        </p>
      )}
      {kind === "Receive serial" ? (
        <DynamicForm key={`serial-${revision}`} schema={serialSchema} busy={save.isPending}
          onSubmit={(v) => save.mutate(v)} submitLabel="Receive unit"
          fields={[...base, { name: "serialNumber", type: "text", label: "Serial number" }]} />
      ) : (
        <DynamicForm key={`${kind}-${revision}`} schema={quantitySchema}
          defaultValues={{ quantity: "1", increase: true }} busy={save.isPending}
          onSubmit={(v) => save.mutate(v)} submitLabel={`Record ${kind.toLowerCase()}`}
          fields={[...base, { name: "quantity", type: "text", label: "Quantity" }, ...extra,
            { name: "notes", type: "text", label: "Notes (optional)", colSpan: 2 }]} />
      )}
    </section>
  );
}
