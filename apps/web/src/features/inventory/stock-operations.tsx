"use client";

import { DynamicForm, ErrorAlert, SuccessBanner, type DynamicFieldConfig } from "@/components/shared";
import {
  invalidateInventoryQueries, listInventoryItems, listStockLocations, receiveSerialUnit, recordStockAdjustment, recordStockIssue, recordStockReceipt,
  recordStockTransfer, type InventoryItem, type StockLocation,
} from "@/lib/api/inventory";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useTranslations } from "next-intl";
import { useState } from "react";
import { z } from "zod";
import { stockQuantity } from "./stock-quantity";

const kinds = ["Receipt", "Issue", "Transfer", "Adjustment", "Receive serial"] as const;
type Operation = typeof kinds[number];
type Translate = (key: string, values?: Record<string, string | number>) => string;

const OPERATION_LABELS: Record<Operation, string> = {
  Receipt: "inventory.receipt",
  Issue: "inventory.issue",
  Transfer: "inventory.transfer",
  Adjustment: "inventory.adjustment",
  "Receive serial": "inventory.receiveSerial",
};

function fields(t: Translate) {
  return {
    inventoryItemId: z.string().min(1, t("inventory.chooseItem")),
    stockLocationId: z.string().min(1, t("inventory.chooseLocation")),
    referenceNumber: z.string().trim().max(150),
  };
}

function serialSchema(t: Translate) {
  return z.object({ ...fields(t), serialNumber: z.string().trim().min(1).max(150) });
}

function quantitySchema(t: Translate) {
  return z.object({
    ...fields(t),
    quantity: stockQuantity.refine((s) => /[1-9]/.test(s), t("inventory.positiveQuantity")),
    notes: z.string().trim().max(2000),
    destination: z.string().optional(),
    increase: z.boolean().optional(),
  });
}

export type StockChoices = { tenantId: string; items: InventoryItem[]; locations: StockLocation[] };

export function StockOperations({ tenantId, items, locations, move, serial }: StockChoices & {
  move: boolean; serial: boolean;
}) {
  const t = useTranslations();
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
    mutationFn: async (values: z.infer<ReturnType<typeof serialSchema>> | z.infer<ReturnType<typeof quantitySchema>>) => {
      const { inventoryItemId, stockLocationId } = values;
      const referenceNumber = values.referenceNumber || undefined;
      if ("serialNumber" in values) {
        await receiveSerialUnit(tenantId, { inventoryItemId, stockLocationId, referenceNumber, serialNumber: values.serialNumber });
      } else {
        const body = { inventoryItemId, quantity: values.quantity, referenceNumber, notes: values.notes || undefined };
        if (kind === "Transfer") {
          if (!values.destination || values.destination === stockLocationId) throw new Error(t("inventory.chooseDifferentDestination"));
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
    return <p className="text-sm text-slate-600">{t("inventory.noStockLocations")}</p>;
  }
  if (!kind) {
    return <p className="text-sm text-slate-600">{t("inventory.noStockActions")}</p>;
  }
  const issueLocations = locationRows.filter((location) => location.locationType === "CUSTODY");
  const operationLocations = kind === "Issue" ? issueLocations : locationRows.filter((location) => location.locationType !== "CUSTODY");
  const sites = operationLocations.map((location) => ({ label: `${location.code} · ${location.name}`, value: location.id }));
  const base: DynamicFieldConfig<keyof ReturnType<typeof fields>>[] = [
    { name: "inventoryItemId", label: t("common.item"), type: "searchable-select", placeholder: t("inventory.chooseItemPlaceholder"),
      onSearch: setItemSearch, loading: itemQuery.isFetching,
      emptyMessage: t("inventory.noItemsMatch"),
      options: itemRows.filter((i) => i.tracksSerial === (kind === "Receive serial"))
        .map((item) => ({ label: `${item.itemCode} · ${item.name}`, value: item.id })) },
    { name: "stockLocationId", label: kind === "Transfer" ? t("inventory.fromLocation") : t("common.location"), type: "searchable-select",
      placeholder: t("inventory.chooseLocationPlaceholder"), onSearch: setLocationSearch, loading: locationQuery.isFetching,
      emptyMessage: t("inventory.noLocationsMatch"), options: sites },
    { name: "referenceNumber", label: t("inventory.referenceOptional"), type: "text" },
  ];
  const extra: DynamicFieldConfig<"destination" | "increase">[] = [];
  if (kind === "Transfer") extra.push({
    name: "destination", label: t("inventory.toLocation"), type: "searchable-select", placeholder: t("inventory.chooseLocationPlaceholder"),
    onSearch: setLocationSearch, loading: locationQuery.isFetching, emptyMessage: t("inventory.noLocationsMatch"), options: sites,
  });
  if (kind === "Adjustment") extra.push({ name: "increase", label: t("inventory.increaseOnHand"), type: "checkbox" });
  return (
    <section className="space-y-4">
      <div className="flex flex-wrap gap-2">
        {available.map((op) => (
          <button key={op} className="control aria-pressed:bg-sky-100" aria-pressed={op === kind} disabled={save.isPending}
            onClick={() => { setSelected(op); save.reset(); }}>{t(OPERATION_LABELS[op])}</button>
        ))}
      </div>
      <ErrorAlert message={save.error?.message} />
      <SuccessBanner message={save.isSuccess ? t("inventory.stockRecorded") : null} />
      {kind === "Receive serial" ? (
        <DynamicForm key={`serial-${revision}`} schema={serialSchema(t)} busy={save.isPending}
          onSubmit={(v) => save.mutate(v)} submitLabel={t("inventory.receiveUnit")}
          fields={[...base, { name: "serialNumber", type: "text", label: t("inventory.serialNumber") }]} />
      ) : (
        <DynamicForm key={`${kind}-${revision}`} schema={quantitySchema(t)}
          defaultValues={{ quantity: "1", increase: true }} busy={save.isPending}
          onSubmit={(v) => save.mutate(v)} submitLabel={t("inventory.recordOperation", { operation: t(OPERATION_LABELS[kind]).toLowerCase() })}
          fields={[...base, { name: "quantity", type: "text", label: t("common.quantity") }, ...extra,
            { name: "notes", type: "text", label: t("common.notesOptional"), colSpan: 2 }]} />
      )}
    </section>
  );
}
