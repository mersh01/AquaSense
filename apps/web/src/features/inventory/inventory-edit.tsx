"use client";

import { DetailDrawer, DynamicForm, ErrorAlert, SuccessBanner } from "@/components/shared";
import {
  updateInventoryItem, updateStockLocation, type InventoryItem, type StockLocation,
} from "@/lib/api/inventory";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { z } from "zod";
import { stockQuantity } from "./stock-quantity";

const itemSchema = z.object({
  name: z.string().trim().min(1).max(200),
  category: z.string().trim().min(1).max(100),
  unitOfMeasure: z.string().trim().min(1).max(30),
  tracksSerial: z.boolean(),
  minimumStock: z.union([stockQuantity, z.literal("")]),
  status: z.enum(["ACTIVE", "INACTIVE"]),
});

const locationSchema = z.object({
  name: z.string().trim().min(1).max(150),
  status: z.enum(["ACTIVE", "INACTIVE"]),
});

export function EditInventoryItem({ tenantId, item, onClose }: {
  tenantId: string; item: InventoryItem; onClose: () => void;
}) {
  const client = useQueryClient();
  const save = useMutation({
    mutationFn: (input: z.infer<typeof itemSchema>) => updateInventoryItem(tenantId, item.id, {
      ...input, minimumStock: input.minimumStock || undefined,
    }),
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: ["inventory", tenantId, "items"] });
      void client.invalidateQueries({ queryKey: ["inventory-options", tenantId] });
      onClose();
    },
  });
  return (
    <DetailDrawer open title={`Edit ${item.itemCode}`} onClose={() => !save.isPending && onClose()}>
      <ErrorAlert message={save.error?.message} />
      <SuccessBanner message={save.isSuccess ? "Item updated." : null} />
      <DynamicForm schema={itemSchema} busy={save.isPending} submitLabel="Save item"
        defaultValues={{
          name: item.name, category: item.category, unitOfMeasure: item.unitOfMeasure,
          tracksSerial: item.tracksSerial, minimumStock: item.minimumStock ?? "",
          status: item.status as "ACTIVE" | "INACTIVE",
        }}
        onSubmit={(values) => save.mutate(values)} fields={[
          { name: "name", label: "Name", type: "text" },
          { name: "category", label: "Category", type: "text" },
          { name: "unitOfMeasure", label: "Unit of measure", type: "text" },
          { name: "minimumStock", label: "Minimum stock", type: "text" },
          { name: "status", label: "Status", type: "select", options: [
            { value: "ACTIVE", label: "ACTIVE" }, { value: "INACTIVE", label: "INACTIVE" },
          ] },
          { name: "tracksSerial", label: "Track by serial number", type: "checkbox", colSpan: 2 },
        ]} />
    </DetailDrawer>
  );
}

export function EditStockLocation({ tenantId, location, onClose }: {
  tenantId: string; location: StockLocation; onClose: () => void;
}) {
  const client = useQueryClient();
  const save = useMutation({
    mutationFn: (input: z.infer<typeof locationSchema>) => updateStockLocation(tenantId, location.id, input),
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: ["inventory", tenantId, "locations"] });
      void client.invalidateQueries({ queryKey: ["inventory-options", tenantId] });
      onClose();
    },
  });
  return (
    <DetailDrawer open title={`Edit ${location.code}`} onClose={() => !save.isPending && onClose()}>
      <ErrorAlert message={save.error?.message} />
      <DynamicForm schema={locationSchema} busy={save.isPending} submitLabel="Save location"
        defaultValues={{ name: location.name, status: location.status as "ACTIVE" | "INACTIVE" }}
        onSubmit={(values) => save.mutate(values)} fields={[
          { name: "name", label: "Name", type: "text" },
          { name: "status", label: "Status", type: "select", options: [
            { value: "ACTIVE", label: "ACTIVE" }, { value: "INACTIVE", label: "INACTIVE" },
          ] },
        ]} />
    </DetailDrawer>
  );
}