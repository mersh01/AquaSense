"use client";

import {
  DynamicForm, EmptyState, ErrorAlert, LoadingState, OrganizationSelector, SuccessBanner,
} from "@/components/shared";
import { createInventoryItem, createStockLocation, invalidateInventoryQueries } from "@/lib/api/inventory";
import { listOrganizationUnits } from "@/lib/api/organization";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useTranslations } from "next-intl";
import { useState } from "react";
import { z } from "zod";
import { stockQuantity } from "./stock-quantity";

type Translate = (key: string) => string;

function itemSchema(t: Translate) {
  return z.object({
    itemCode: z.string().trim().min(1, t("inventory.enterItemCode")).max(100),
    name: z.string().trim().min(1, t("inventory.enterName")).max(200),
    category: z.string().trim().min(1, t("inventory.enterCategory")).max(100),
    unitOfMeasure: z.string().trim().min(1, t("inventory.enterUnit")).max(30),
    tracksSerial: z.boolean(),
    minimumStock: z.union([stockQuantity, z.literal("")]).optional(),
  });
}

function locationSchema(t: Translate) {
  return z.object({
    name: z.string().trim().min(1, t("inventory.enterName")).max(150),
    code: z.string().trim().min(1, t("inventory.enterCode")).max(100),
  });
}

export function ItemRegistration({ tenantId }: { tenantId: string }) {
  const t = useTranslations();
  const client = useQueryClient();
  const [revision, setRevision] = useState(0);
  const schema = itemSchema(t);
  const create = useMutation({
    mutationFn: (input: z.infer<typeof schema>) => createInventoryItem(tenantId, {
      itemCode: input.itemCode,
      name: input.name,
      category: input.category,
      unitOfMeasure: input.unitOfMeasure,
      tracksSerial: input.tracksSerial,
      minimumStock: input.minimumStock || undefined,
    }),
    onSuccess: () => {
      setRevision((value) => value + 1);
      return invalidateInventoryQueries(client, tenantId);
    },
  });
  return (
    <section className="space-y-3">
      <SuccessBanner message={create.data && t("inventory.addedItem", { name: create.data.name, code: create.data.itemCode })} />
      <ErrorAlert message={create.error?.message} />
      <DynamicForm key={revision} schema={schema} defaultValues={{ tracksSerial: false, minimumStock: "" }}
        busy={create.isPending} submitLabel={t("inventory.createItem")} onSubmit={(values) => create.mutate(values)}
        fields={[
          { name: "itemCode", label: t("inventory.itemCode"), type: "text" },
          { name: "name", label: t("common.name"), type: "text" },
          { name: "category", label: t("inventory.category"), type: "text" },
          { name: "unitOfMeasure", label: t("inventory.unitOfMeasure"), type: "text" },
          { name: "minimumStock", label: t("inventory.minimumStockOptional"), type: "text" },
          { name: "tracksSerial", label: t("inventory.trackSerial"), type: "checkbox", colSpan: 2 },
        ]} />
    </section>
  );
}

export function LocationRegistration({ tenantId }: { tenantId: string }) {
  const t = useTranslations();
  const client = useQueryClient();
  const [unit, setUnit] = useState("");
  const [revision, setRevision] = useState(0);
  const schema = locationSchema(t);
  const units = useQuery({
    queryKey: ["organization-units", tenantId],
    queryFn: () => listOrganizationUnits(tenantId),
  });
  const create = useMutation({
    mutationFn: (input: z.infer<typeof schema>) => {
      if (!z.guid().safeParse(unit).success) throw new Error(t("inventory.chooseOrgUnit"));
      return createStockLocation(tenantId, { organizationUnitId: unit, ...input });
    },
    onSuccess: () => {
      setRevision((value) => value + 1);
      return invalidateInventoryQueries(client, tenantId);
    },
  });
  return (
    <section className="space-y-3">
      <SuccessBanner message={create.data && t("inventory.addedLocation", { name: create.data.name })} />
      <ErrorAlert message={units.error?.message} onRetry={() => void units.refetch()} />
      <ErrorAlert message={create.error?.message} />
      {units.isPending && <LoadingState />}
      {!units.isPending && !units.data?.length && (
        <EmptyState title={t("inventory.noOrgUnits")} description={t("inventory.createOrgUnitFirst")} />
      )}
      {units.data?.length ? (
        <>
          <label className="block space-y-1 text-sm">
            <span>{t("common.organizationUnit")}</span>
            <OrganizationSelector units={units.data} value={unit || null} disabled={create.isPending}
              onChange={(id) => setUnit(id ?? "")} />
          </label>
          <DynamicForm key={`${revision}-${unit}`} schema={schema}
            busy={create.isPending} submitLabel={t("inventory.createLocation")}
            onSubmit={(values) => create.mutate(values)}
            fields={[
              { name: "code", label: t("inventory.locationCode"), type: "text" },
              { name: "name", label: t("common.name"), type: "text" },
            ]} />
        </>
      ) : null}
    </section>
  );
}
