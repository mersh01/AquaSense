"use client";

import { DetailDrawer, DynamicForm, ErrorAlert, SuccessBanner } from "@/components/shared";
import {
  invalidateInventoryQueries, updateInventoryItem, updateStockLocation, type InventoryItem, type StockLocation,
} from "@/lib/api/inventory";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useTranslations } from "next-intl";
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
  const t = useTranslations();
  const client = useQueryClient();
  const save = useMutation({
    mutationFn: (input: z.infer<typeof itemSchema>) => updateInventoryItem(tenantId, item.id, {
      ...input, minimumStock: input.minimumStock || undefined,
    }),
    onSuccess: async () => {
      await invalidateInventoryQueries(client, tenantId);
      onClose();
    },
  });
  return (
    <DetailDrawer open title={t("inventory.editItem", { code: item.itemCode })} onClose={() => !save.isPending && onClose()}>
      <ErrorAlert message={save.error?.message} />
      <SuccessBanner message={save.isSuccess ? t("inventory.itemUpdated") : null} />
      <DynamicForm schema={itemSchema} busy={save.isPending} submitLabel={t("inventory.saveItem")}
        defaultValues={{
          name: item.name, category: item.category, unitOfMeasure: item.unitOfMeasure,
          tracksSerial: item.tracksSerial, minimumStock: item.minimumStock ?? "",
          status: item.status as "ACTIVE" | "INACTIVE",
        }}
        onSubmit={(values) => save.mutate(values)} fields={[
          { name: "name", label: t("common.name"), type: "text" },
          { name: "category", label: t("inventory.category"), type: "text" },
          { name: "unitOfMeasure", label: t("inventory.unitOfMeasure"), type: "text" },
          { name: "minimumStock", label: t("inventory.minimumStock"), type: "text" },
          { name: "status", label: t("common.status"), type: "select", options: [
            { value: "ACTIVE", label: t("inventory.statusActive") }, { value: "INACTIVE", label: t("inventory.statusInactive") },
          ] },
          { name: "tracksSerial", label: t("inventory.trackSerial"), type: "checkbox", colSpan: 2 },
        ]} />
    </DetailDrawer>
  );
}

export function EditStockLocation({ tenantId, location, onClose }: {
  tenantId: string; location: StockLocation; onClose: () => void;
}) {
  const t = useTranslations();
  const client = useQueryClient();
  const save = useMutation({
    mutationFn: (input: z.infer<typeof locationSchema>) => updateStockLocation(tenantId, location.id, input),
    onSuccess: async () => {
      await invalidateInventoryQueries(client, tenantId);
      onClose();
    },
  });
  return (
    <DetailDrawer open title={t("inventory.editLocation", { code: location.code })} onClose={() => !save.isPending && onClose()}>
      <ErrorAlert message={save.error?.message} />
      <DynamicForm schema={locationSchema} busy={save.isPending} submitLabel={t("inventory.saveLocation")}
        defaultValues={{ name: location.name, status: location.status as "ACTIVE" | "INACTIVE" }}
        onSubmit={(values) => save.mutate(values)} fields={[
          { name: "name", label: t("common.name"), type: "text" },
          { name: "status", label: t("common.status"), type: "select", options: [
            { value: "ACTIVE", label: t("inventory.statusActive") }, { value: "INACTIVE", label: t("inventory.statusInactive") },
          ] },
        ]} />
    </DetailDrawer>
  );
}
