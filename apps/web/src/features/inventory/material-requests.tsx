"use client";

import {
  DataTable,
  DetailDrawer,
  DynamicForm,
  ErrorAlert,
  SearchableSelect,
  StatusBadge,
  SuccessBanner,
} from "@/components/shared";
import {
  approveMaterialRequest,
  cancelMaterialRequest,
  getMaterialRequest,
  handOverMaterialRequest,
  invalidateInventoryQueries,
  listMaterialHoldings,
  listMaterialRequestEvents,
  listMaterialRequests,
  listOpenAssignedWorkOrders,
  MATERIAL_REQUEST_PURPOSES,
  receiveMaterialRequest,
  rejectMaterialRequest,
  returnMaterialRequest,
  listInventoryItems,
  listSerialUnits,
  getStockLocation,
  listStockLocations,
  submitMaterialRequest,
  currentReviewerId,
  type InventoryItem,
  type MaterialHoldings,
  type MaterialRequestDetail,
  type MaterialRequestPurpose,
  type MaterialRequestSummary,
  type StockLocation,
} from "@/lib/api/inventory";
import { MaterialCustodyTransfers } from "./material-custody-transfers";
import { listTenantMembers } from "@/lib/api/roles";
import { useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { useLocaleFormatters } from "@/i18n/format";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { zodResolver } from "@hookform/resolvers/zod";
import { useTranslations } from "next-intl";
import { useMemo, useState } from "react";
import { Controller, useFieldArray, useForm, useWatch } from "react-hook-form";
import { z } from "zod";
import { stockQuantity } from "./stock-quantity";

type Translate = (key: string, values?: Record<string, string | number>) => string;

const PURPOSE_KEYS: Record<MaterialRequestPurpose, string> = {
  CUSTOMER_WORK_ORDER: "inventory.purposeWorkOrder",
  NETWORK_PLANT: "inventory.purposeNetwork",
  INTERNAL: "inventory.purposeInternal",
  STANDING_STOCK: "inventory.purposeStanding",
};

function purposeLabel(purpose: string, t: Translate) {
  const key = PURPOSE_KEYS[purpose as MaterialRequestPurpose];
  return key ? t(key) : purpose.replaceAll("_", " ").toLowerCase();
}

function submitSchema(t: Translate) {
  return z
    .object({
      sourceStockLocationId: z.string().min(1, t("inventory.chooseStore")),
      purpose: z.enum(MATERIAL_REQUEST_PURPOSES),
      workOrderId: z.string().trim().optional(),
      quantityLines: z.array(
        z.object({
          inventoryItemId: z.string().trim().optional(),
          requestedQuantity: z.string().trim().optional(),
        }),
      ),
      serialLines: z.array(
        z.object({
          serialInventoryItemId: z.string().trim().optional(),
          serialUnitId: z.string().trim().optional(),
        }),
      ),
    })
    .superRefine((values, ctx) => {
      const quantityLines = values.quantityLines.filter(
        (line) => line.inventoryItemId?.length || line.requestedQuantity?.length,
      );
      const serialLines = values.serialLines.filter(
        (line) => line.serialInventoryItemId?.length || line.serialUnitId?.length,
      );
      if (!quantityLines.length && !serialLines.length) {
        ctx.addIssue({
          code: "custom",
          message: t("inventory.addLine"),
          path: ["quantityLines", 0, "inventoryItemId"],
        });
      }
      values.quantityLines.forEach((line, index) => {
        const qtyItem = line.inventoryItemId?.length;
        const qty = line.requestedQuantity?.length;
        if (!qtyItem && !qty) return;
        if (qtyItem && !qty) {
          ctx.addIssue({
            code: "custom",
            message: t("inventory.enterQuantity"),
            path: ["quantityLines", index, "requestedQuantity"],
          });
        }
        if (qty && !qtyItem) {
          ctx.addIssue({
            code: "custom",
            message: t("inventory.chooseQuantityItem"),
            path: ["quantityLines", index, "inventoryItemId"],
          });
        }
        if (qtyItem && qty) {
          const parsed = stockQuantity.safeParse(line.requestedQuantity);
          if (!parsed.success || !/[1-9]/.test(parsed.data)) {
            ctx.addIssue({
              code: "custom",
              message: t("inventory.positiveQuantity"),
              path: ["quantityLines", index, "requestedQuantity"],
            });
          }
        }
      });
      values.serialLines.forEach((line, index) => {
        const serialItem = line.serialInventoryItemId?.length;
        const serial = line.serialUnitId?.length;
        if (!serialItem && !serial) return;
        if (serialItem && !serial) {
          ctx.addIssue({
            code: "custom",
            message: t("inventory.chooseSerialUnit"),
            path: ["serialLines", index, "serialUnitId"],
          });
        }
        if (serial && !serialItem) {
          ctx.addIssue({
            code: "custom",
            message: t("inventory.chooseSerialItem"),
            path: ["serialLines", index, "serialInventoryItemId"],
          });
        }
      });
      if (values.purpose === "CUSTOMER_WORK_ORDER" && !values.workOrderId?.trim()) {
        ctx.addIssue({ code: "custom", message: t("inventory.chooseWorkOrder"), path: ["workOrderId"] });
      }
    });
}

const rejectSchema = z.object({
  reason: z.string().trim().max(2000).optional(),
});

function memberLabel(id: string, members: Map<string, string>, fallback: string) {
  return members.get(id) ?? fallback;
}

type SubmitValues = z.infer<ReturnType<typeof submitSchema>>;

function QuantityLineFields({
  index,
  control,
  register,
  tenantId,
  qtyItemOptions,
  errorItem,
  errorQuantity,
}: {
  index: number;
  control: ReturnType<typeof useForm<SubmitValues>>["control"];
  register: ReturnType<typeof useForm<SubmitValues>>["register"];
  tenantId: string;
  qtyItemOptions: { value: string; label: string }[];
  errorItem?: string;
  errorQuantity?: string;
}) {
  const t = useTranslations();
  const [itemSearch, setItemSearch] = useState("");
  const qtyItems = useQuery({
    queryKey: ["inventory", tenantId, "request-qty-items", itemSearch],
    queryFn: () => listInventoryItems(tenantId, 0, 50, itemSearch),
  });
  const qtyChoices = (qtyItems.data?.content ?? [])
    .filter((item) => item.status === "ACTIVE" && !item.tracksSerial)
    .map((item) => ({ value: item.id, label: `${item.itemCode} · ${item.name}` }));
  const fieldClass = "control w-full";
  const labelClass = "mb-1 block text-sm font-medium text-slate-700";
  const itemLabel = index === 0 ? t("common.item") : t("inventory.itemNumbered", { n: index + 1 });
  const quantityLabel = index === 0 ? t("common.quantity") : t("inventory.quantityNumbered", { n: index + 1 });
  return (
    <>
      <label>
        <span className={labelClass}>{itemLabel}</span>
        <Controller
          control={control}
          name={`quantityLines.${index}.inventoryItemId`}
          render={({ field }) => (
            <SearchableSelect
              id={index === 0 ? "inventoryItemId" : `inventoryItemId-${index}`}
              options={qtyChoices.length || itemSearch ? qtyChoices : qtyItemOptions}
              value={field.value || null}
              onChange={(value) => field.onChange(value ?? "")}
              placeholder={t("common.none")}
              searchPlaceholder={t("inventory.searchItems")}
              onSearch={setItemSearch}
              loading={qtyItems.isFetching && qtyChoices.length === 0 && qtyItemOptions.length === 0}
              error={qtyItems.isError && qtyItemOptions.length === 0 ? qtyItems.error.message : null}
              emptyMessage={t("inventory.noItemsMatch")}
            />
          )}
        />
        {errorItem ? <p className="text-sm text-red-700">{errorItem}</p> : null}
      </label>
      <label>
        <span className={labelClass}>{quantityLabel}</span>
        <input className={fieldClass} {...register(`quantityLines.${index}.requestedQuantity`)} />
        {errorQuantity ? <p className="text-sm text-red-700">{errorQuantity}</p> : null}
      </label>
    </>
  );
}

function SerialLineFields({
  index,
  control,
  setValue,
  tenantId,
  storeId,
  serialItemOptions,
  errorItem,
  errorSerial,
}: {
  index: number;
  control: ReturnType<typeof useForm<SubmitValues>>["control"];
  setValue: ReturnType<typeof useForm<SubmitValues>>["setValue"];
  tenantId: string;
  storeId: string;
  serialItemOptions: { value: string; label: string }[];
  errorItem?: string;
  errorSerial?: string;
}) {
  const t = useTranslations();
  const serialItemId = useWatch({ control, name: `serialLines.${index}.serialInventoryItemId` });
  const [serialItemSearch, setSerialItemSearch] = useState("");
  const [serialSearch, setSerialSearch] = useState("");
  const serialItems = useQuery({
    queryKey: ["inventory", tenantId, "request-serial-items", serialItemSearch],
    queryFn: () => listInventoryItems(tenantId, 0, 50, serialItemSearch),
  });
  const serialItemChoices = (serialItems.data?.content ?? [])
    .filter((item) => item.status === "ACTIVE" && item.tracksSerial)
    .map((item) => ({ value: item.id, label: `${item.itemCode} · ${item.name}` }));
  const serials = useQuery({
    queryKey: ["inventory", tenantId, "serials-at-store", storeId, serialItemId, serialSearch],
    queryFn: () =>
      listSerialUnits(tenantId, 0, 50, {
        q: serialSearch,
        stockLocationId: storeId,
        inventoryItemId: serialItemId,
        status: "IN_STOCK",
      }),
    enabled: Boolean(storeId && serialItemId),
  });
  const serialOptions = (serials.data?.content ?? []).map((unit) => ({
    value: unit.id,
    label: unit.serialNumber,
  }));
  const labelClass = "mb-1 block text-sm font-medium text-slate-700";
  const itemLabel = index === 0 ? t("inventory.serialTrackedItem") : t("inventory.serialTrackedItemNumbered", { n: index + 1 });
  const serialLabel = index === 0 ? t("inventory.serialUnitAtStore") : t("inventory.serialUnitAtStoreNumbered", { n: index + 1 });
  return (
    <>
      <label>
        <span className={labelClass}>{itemLabel}</span>
        <Controller
          control={control}
          name={`serialLines.${index}.serialInventoryItemId`}
          render={({ field }) => (
            <SearchableSelect
              id={index === 0 ? "serialInventoryItemId" : `serialInventoryItemId-${index}`}
              options={serialItemChoices.length || serialItemSearch ? serialItemChoices : serialItemOptions}
              value={field.value || null}
              onChange={(value) => {
                field.onChange(value ?? "");
                setValue(`serialLines.${index}.serialUnitId`, "");
              }}
              placeholder={t("common.none")}
              searchPlaceholder={t("inventory.searchSerialItems")}
              onSearch={setSerialItemSearch}
              loading={serialItems.isFetching && serialItemOptions.length === 0}
              error={serialItems.isError && serialItemOptions.length === 0 ? serialItems.error.message : null}
              emptyMessage={t("inventory.noSerialItemsMatch")}
            />
          )}
        />
        {errorItem ? <p className="text-sm text-red-700">{errorItem}</p> : null}
      </label>
      <label>
        <span className={labelClass}>{serialLabel}</span>
        <Controller
          control={control}
          name={`serialLines.${index}.serialUnitId`}
          render={({ field }) => (
            <SearchableSelect
              id={index === 0 ? "serialUnitId" : `serialUnitId-${index}`}
              options={serialOptions}
              value={field.value || null}
              onChange={(value) => field.onChange(value ?? "")}
              placeholder={t("inventory.selectSerialUnit")}
              searchPlaceholder={t("inventory.searchSerials")}
              disabled={!serialItemId || !storeId}
              onSearch={setSerialSearch}
              loading={serials.isFetching}
              error={serials.error?.message}
              emptyMessage={t("inventory.noSerialsMatch")}
            />
          )}
        />
        {serials.isFetching ? <p className="text-xs text-slate-500">{t("inventory.loadingSerials")}</p> : null}
        {errorSerial ? <p className="text-sm text-red-700">{errorSerial}</p> : null}
      </label>
    </>
  );
}

function MaterialRequestSubmitForm({
  formKey,
  siteOptions,
  qtyItemOptions,
  serialItemOptions,
  locations,
  tenantId,
  busy,
  error,
  onSubmit,
}: {
  formKey: number;
  siteOptions: { value: string; label: string }[];
  qtyItemOptions: { value: string; label: string }[];
  serialItemOptions: { value: string; label: string }[];
  locations: StockLocation[];
  tenantId: string;
  busy: boolean;
  error?: string | null;
  onSubmit: (values: SubmitValues) => void;
}) {
  const t = useTranslations();
  const schema = submitSchema(t);
  const {
    register,
    control,
    handleSubmit,
    setValue,
    formState: { errors, isSubmitting },
  } = useForm<SubmitValues>({
    resolver: zodResolver(schema),
    defaultValues: {
      sourceStockLocationId: "",
      purpose: "INTERNAL",
      workOrderId: "",
      quantityLines: [{ inventoryItemId: "", requestedQuantity: "" }],
      serialLines: [],
    },
  });
  const quantityLines = useFieldArray({ control, name: "quantityLines" });
  const serialLines = useFieldArray({ control, name: "serialLines" });
  const storeId = useWatch({ control, name: "sourceStockLocationId" });
  const purpose = useWatch({ control, name: "purpose" });
  const workOrderId = useWatch({ control, name: "workOrderId" });
  const [storeSearch, setStoreSearch] = useState("");
  const [selectedStore, setSelectedStore] = useState<StockLocation | null>(null);
  const stores = useQuery({
    queryKey: ["inventory", tenantId, "request-stores", storeSearch],
    queryFn: () => listStockLocations(tenantId, 0, 50, storeSearch),
  });
  const searchedStores = (stores.data?.content ?? []).filter((location) => location.status === "ACTIVE");
  const storeChoices = searchedStores.length || storeSearch
    ? searchedStores.map((location) => ({ value: location.id, label: `${location.code} · ${location.name}` }))
    : siteOptions;
  const organizationUnitId = selectedStore?.organizationUnitId
    ?? locations.find((location) => location.id === storeId)?.organizationUnitId
    ?? searchedStores.find((location) => location.id === storeId)?.organizationUnitId;
  const openWorkOrders = useQuery({
    queryKey: ["inventory", tenantId, "open-work-orders", organizationUnitId],
    queryFn: () => listOpenAssignedWorkOrders(tenantId, organizationUnitId),
    enabled: Boolean(organizationUnitId),
  });
  const workOrderOptions = (openWorkOrders.data ?? []).map((order) => ({
    value: order.id,
    label: [order.number, order.issueType, order.connectionAddress].filter(Boolean).join(" · "),
    description: order.status,
  }));
  const fieldClass = "control w-full";
  const labelClass = "mb-1 block text-sm font-medium text-slate-700";
  return (
    <form
      key={formKey}
      className="grid gap-3 sm:grid-cols-2"
      onSubmit={(event) => void handleSubmit(onSubmit)(event)}
    >
      <label className="sm:col-span-2">
        <span className={labelClass}>{t("inventory.issueFromStore")}</span>
        <Controller
          control={control}
          name="sourceStockLocationId"
          render={({ field }) => (
            <SearchableSelect
              id="sourceStockLocationId"
              options={storeChoices}
              value={field.value || null}
              onChange={(value) => {
                field.onChange(value ?? "");
                const match = searchedStores.find((location) => location.id === value)
                  ?? locations.find((location) => location.id === value)
                  ?? null;
                setSelectedStore(match);
              }}
              placeholder={t("inventory.selectStore")}
              searchPlaceholder={t("inventory.searchStores")}
              onSearch={setStoreSearch}
              loading={stores.isFetching && storeChoices.length === 0}
              error={stores.isError && storeChoices.length === 0 ? stores.error.message : null}
              emptyMessage={t("inventory.noStoresMatch")}
            />
          )}
        />
        {errors.sourceStockLocationId ? (
          <p className="text-sm text-red-700">{errors.sourceStockLocationId.message}</p>
        ) : null}
      </label>
      <label>
        <span className={labelClass}>{t("inventory.purpose")}</span>
        <select className={fieldClass} {...register("purpose")}>
          {MATERIAL_REQUEST_PURPOSES.map((purposeOption) => (
            <option key={purposeOption} value={purposeOption}>
              {purposeLabel(purposeOption, t)}
            </option>
          ))}
        </select>
      </label>
      <label className="sm:col-span-2">
        <span className={labelClass}>
          {purpose === "CUSTOMER_WORK_ORDER" ? t("inventory.workOrder") : t("inventory.workOrderOptional")}
        </span>
        <SearchableSelect
          id="workOrderId"
          options={workOrderOptions}
          value={workOrderId || null}
          onChange={(value) => setValue("workOrderId", value ?? "", { shouldValidate: true })}
          placeholder={storeId ? t("inventory.selectOpenWorkOrder") : t("inventory.chooseStoreFirst")}
          searchPlaceholder={t("inventory.searchWorkOrders")}
          disabled={!storeId || openWorkOrders.isPending}
          aria-invalid={Boolean(errors.workOrderId)}
        />
        {openWorkOrders.isFetching ? <p className="text-xs text-slate-500">{t("inventory.loadingWorkOrders")}</p> : null}
        {openWorkOrders.error ? (
          <p className="text-sm text-red-700">{openWorkOrders.error.message}</p>
        ) : null}
        {errors.workOrderId ? (
          <p className="text-sm text-red-700">{errors.workOrderId.message}</p>
        ) : null}
      </label>
      <p className="sm:col-span-2 text-sm font-medium text-slate-800">{t("inventory.quantityLines")}</p>
      {quantityLines.fields.map((line, index) => (
        <QuantityLineFields
          key={line.id}
          index={index}
          control={control}
          register={register}
          tenantId={tenantId}
          qtyItemOptions={qtyItemOptions}
          errorItem={errors.quantityLines?.[index]?.inventoryItemId?.message}
          errorQuantity={errors.quantityLines?.[index]?.requestedQuantity?.message}
        />
      ))}
      {errors.quantityLines?.[0]?.inventoryItemId?.message === t("inventory.addLine") ? (
        <p className="sm:col-span-2 text-sm text-red-700">{t("inventory.addLine")}</p>
      ) : null}
      <div className="sm:col-span-2">
        <button
          type="button"
          className="text-sm text-sky-800 hover:underline"
          onClick={() => quantityLines.append({ inventoryItemId: "", requestedQuantity: "" })}
        >
          {t("inventory.addQuantityLine")}
        </button>
      </div>
      <p className="sm:col-span-2 text-sm font-medium text-slate-800">{t("inventory.serialMeterLinesOptional")}</p>
      {serialLines.fields.map((line, index) => (
        <SerialLineFields
          key={line.id}
          index={index}
          control={control}
          setValue={setValue}
          tenantId={tenantId}
          storeId={storeId}
          serialItemOptions={serialItemOptions}
          errorItem={errors.serialLines?.[index]?.serialInventoryItemId?.message}
          errorSerial={errors.serialLines?.[index]?.serialUnitId?.message}
        />
      ))}
      <div className="sm:col-span-2">
        <button
          type="button"
          className="text-sm text-sky-800 hover:underline"
          onClick={() => serialLines.append({ serialInventoryItemId: "", serialUnitId: "" })}
        >
          {t("inventory.addSerialLine")}
        </button>
      </div>
      {error ? <p className="sm:col-span-2 text-sm text-red-700">{error}</p> : null}
      <button type="submit" className="btn sm:col-span-2" disabled={busy || isSubmitting}>
        {t("inventory.submitRequest")}
      </button>
    </form>
  );
}

function HoldingsSummary({
  holdings,
  itemLabel,
  locationLabel,
}: {
  holdings: MaterialHoldings | undefined;
  itemLabel: (id: string) => string;
  locationLabel: (id: string) => string;
}) {
  const t = useTranslations();
  if (!holdings) return null;
  const quantityHoldings = holdings.quantityHoldings ?? [];
  const serialHoldings = holdings.serialHoldings ?? [];
  const pending = holdings.awaitingReceipt ?? [];
  const hasQty = quantityHoldings.length > 0;
  const hasSerial = serialHoldings.length > 0;
  if (!hasQty && !hasSerial && !pending.length) {
    return <p className="text-sm text-slate-600">{t("inventory.nothingInCustody")}</p>;
  }
  return (
    <div className="space-y-3 text-sm">
      {hasQty ? (
        <ul className="space-y-1">
          {quantityHoldings.map((line) => (
            <li key={`${line.inventoryItemId}-${line.stockLocationId}`}>
              {t("inventory.holdingOnHand", { item: itemLabel(line.inventoryItemId), quantity: line.quantityOnHand })}
              {line.quantityReserved && line.quantityReserved !== "0" ? ` ${t("inventory.reservedQuantity", { quantity: line.quantityReserved })}` : ""}
            </li>
          ))}
        </ul>
      ) : null}
      {hasSerial ? (
        <ul className="space-y-1">
          {serialHoldings.map((unit) => (
            <li key={unit.serialUnitId}>
              {itemLabel(unit.inventoryItemId)} · {unit.serialNumber} · <StatusBadge status={unit.status} />
            </li>
          ))}
        </ul>
      ) : null}
      {pending.length ? (
        <p className="text-slate-600">
          {t("inventory.awaitingReceipt", {
            count: pending.length,
            suffix: pending.length === 1 ? "" : "s",
            locations: pending.map((p) => locationLabel(p.sourceStockLocationId)).join(", "),
          })}
        </p>
      ) : null}
    </div>
  );
}

function LineQuantities({
  lines,
  itemLabels,
  defaults,
  onSubmit,
  busy,
  submitLabel,
}: {
  lines: MaterialRequestDetail["lines"];
  itemLabels: (id: string) => string;
  defaults: (line: MaterialRequestDetail["lines"][number]) => string;
  onSubmit: (values: { lineId: string; quantity: string }[]) => void;
  busy: boolean;
  submitLabel: string;
}) {
  const t = useTranslations();
  const [quantities, setQuantities] = useState(() =>
    Object.fromEntries(lines.map((line) => [line.id, defaults(line)])),
  );
  return (
    <form
      className="space-y-3"
      onSubmit={(event) => {
        event.preventDefault();
        onSubmit(
          lines.map((line) => ({
            lineId: line.id,
            quantity: quantities[line.id] ?? defaults(line),
          })),
        );
      }}
    >
      <ul className="space-y-2 text-sm">
        {lines.map((line) => (
          <li key={line.id} className="flex flex-wrap items-center gap-2">
            <span className="min-w-[8rem] text-slate-600">{itemLabels(line.inventoryItemId)}</span>
            <input
              className="control w-28"
              type="text"
              inputMode="decimal"
              aria-label={t("inventory.quantityForLine", { id: line.id })}
              value={quantities[line.id] ?? ""}
              onChange={(e) => setQuantities((prev) => ({ ...prev, [line.id]: e.target.value }))}
            />
          </li>
        ))}
      </ul>
      <button className="control primary" type="submit" disabled={busy}>
        {submitLabel}
      </button>
    </form>
  );
}

function MaterialRequestDrawer({
  tenantId,
  requestId,
  itemLabels,
  locationLabel,
  memberLabels,
  currentUserId,
  onClose,
}: {
  tenantId: string;
  requestId: string;
  itemLabels: (id: string) => string;
  locationLabel: (id: string) => string;
  memberLabels: Map<string, string>;
  currentUserId?: string;
  onClose: () => void;
}) {
  const t = useTranslations();
  const { formatDateTime } = useLocaleFormatters();
  const client = useQueryClient();
  const { can } = useTenantPermissions(tenantId);
  const staffFallback = t("inventory.staffMember");
  const detail = useQuery({
    queryKey: ["inventory", tenantId, "material-request", requestId],
    queryFn: () => getMaterialRequest(tenantId, requestId),
  });
  const events = useQuery({
    queryKey: ["inventory", tenantId, "material-request", requestId, "events"],
    queryFn: () => listMaterialRequestEvents(tenantId, requestId),
    enabled: Boolean(detail.data),
  });
  const invalidate = () =>
    Promise.all([
      invalidateInventoryQueries(client, tenantId),
      client.invalidateQueries({ queryKey: ["inventory", tenantId, "material-requests"] }),
      client.invalidateQueries({ queryKey: ["inventory", tenantId, "material-request", requestId] }),
      client.invalidateQueries({ queryKey: ["inventory", tenantId, "material-holdings"] }),
    ]);

  const act = useMutation({
    mutationFn: async (action: () => Promise<MaterialRequestDetail>) => action(),
    onSuccess: () => invalidate(),
  });

  const data = detail.data;
  const status = data?.request.status ?? "";

  return (
    <DetailDrawer
      open
      title={t("inventory.materialRequest")}
      subtitle={requestId}
      onClose={() => !act.isPending && onClose()}
    >
      {detail.error ? (
        <ErrorAlert message={detail.error.message} onRetry={() => void detail.refetch()} />
      ) : detail.isPending || !data ? (
        <p className="text-sm text-slate-600">{t("common.loadingEllipsis")}</p>
      ) : (
        <div className="space-y-4 text-sm">
          <dl className="grid gap-2 sm:grid-cols-2">
            <div>
              <dt className="text-slate-500">{t("common.status")}</dt>
              <dd>
                <StatusBadge status={data.request.status} />
              </dd>
            </div>
            <div>
              <dt className="text-slate-500">{t("inventory.submitted")}</dt>
              <dd>{formatDateTime(data.request.submittedAt)}</dd>
            </div>
            <div>
              <dt className="text-slate-500">{t("inventory.purpose")}</dt>
              <dd>{purposeLabel(data.request.purpose, t)}</dd>
            </div>
            <div>
              <dt className="text-slate-500">{t("inventory.workOrder")}</dt>
              <dd>{data.request.workOrderNumber ?? data.request.workOrderId ?? "—"}</dd>
            </div>
            <div>
              <dt className="text-slate-500">{t("inventory.store")}</dt>
              <dd>{locationLabel(data.request.sourceStockLocationId)}</dd>
            </div>
            <div>
              <dt className="text-slate-500">{t("inventory.recipient")}</dt>
              <dd>{memberLabel(data.request.recipientUserId, memberLabels, staffFallback)}</dd>
            </div>
            <div>
              <dt className="text-slate-500">{t("inventory.requester")}</dt>
              <dd>{memberLabel(data.request.requesterUserId, memberLabels, staffFallback)}</dd>
            </div>
            {data.request.rejectionReason ? (
              <div className="sm:col-span-2">
                <dt className="text-slate-500">{t("inventory.rejectionReason")}</dt>
                <dd>{data.request.rejectionReason}</dd>
              </div>
            ) : null}
          </dl>
          <table className="w-full text-left text-sm">
            <thead>
              <tr className="border-b text-slate-500">
                <th className="py-1 pr-2">{t("common.item")}</th>
                <th className="py-1 pr-2">{t("inventory.qtyRequested")}</th>
                <th className="py-1 pr-2">{t("inventory.qtyApproved")}</th>
                <th className="py-1 pr-2">{t("inventory.qtyHanded")}</th>
                <th className="py-1 pr-2">{t("inventory.qtyReceived")}</th>
                <th className="py-1 pr-2">{t("inventory.qtyReturned")}</th>
                <th className="py-1 pr-2">{t("inventory.qtyUsed")}</th>
                <th className="py-1">{t("inventory.qtyTransferred")}</th>
              </tr>
            </thead>
            <tbody>
              {data.lines.map((line) => (
                <tr key={line.id} className="border-b border-slate-100">
                  <td className="py-1 pr-2">{itemLabels(line.inventoryItemId)}</td>
                  <td className="py-1 pr-2">{line.requestedQuantity}</td>
                  <td className="py-1 pr-2">{line.approvedQuantity ?? "—"}</td>
                  <td className="py-1 pr-2">{line.handedOverQuantity ?? "—"}</td>
                  <td className="py-1 pr-2">{line.receivedQuantity ?? "—"}</td>
                  <td className="py-1 pr-2">{line.returnedQuantity ?? "—"}</td>
                  <td className="py-1 pr-2">{line.usedQuantity ?? "—"}</td>
                  <td className="py-1">{line.transferredQuantity ?? "—"}</td>
                </tr>
              ))}
            </tbody>
          </table>
          {events.data?.content.length ? (
            <details className="text-sm">
              <summary className="cursor-pointer font-medium text-slate-700">{t("inventory.requestHistory")}</summary>
              <ul className="mt-2 max-h-40 space-y-1 overflow-y-auto text-slate-600">
                {events.data.content.map((event) => (
                  <li key={event.id}>
                    {formatDateTime(event.createdAt)} · {event.eventType.replaceAll("_", " ")}
                  </li>
                ))}
              </ul>
            </details>
          ) : null}
          {act.error ? <ErrorAlert message={act.error.message} /> : null}
          {act.isSuccess ? <SuccessBanner message={t("inventory.requestUpdated")} /> : null}
          <div className="space-y-3 border-t pt-3">
            {status === "SUBMITTED" &&
            can(Permission.inventoryMaterialApprove) &&
            currentUserId &&
            currentUserId !== data.request.requesterUserId ? (
              <>
                <button
                  className="control primary"
                  type="button"
                  disabled={act.isPending}
                  onClick={() => act.mutate(() => approveMaterialRequest(tenantId, requestId))}
                >
                  {t("inventory.approveAllRequested")}
                </button>
                <DynamicForm
                  schema={rejectSchema}
                  fields={[{ name: "reason", label: t("inventory.rejectionReasonOptional"), type: "textarea", colSpan: 2 }]}
                  submitLabel={t("inventory.rejectRequest")}
                  busy={act.isPending}
                  onSubmit={(values) =>
                    act.mutate(() => rejectMaterialRequest(tenantId, requestId, values.reason))
                  }
                />
              </>
            ) : null}
            {(status === "SUBMITTED" || status === "APPROVED") &&
            can(Permission.inventoryMaterialRequest) &&
            currentUserId === data.request.requesterUserId ? (
              <button
                className="control"
                type="button"
                disabled={act.isPending}
                onClick={() => act.mutate(() => cancelMaterialRequest(tenantId, requestId))}
              >
                {t("inventory.cancelRequest")}
              </button>
            ) : null}
            {status === "APPROVED" &&
            can(Permission.inventoryMaterialHandover) &&
            currentUserId !== data.request.recipientUserId ? (
              <LineQuantities
                lines={data.lines}
                itemLabels={itemLabels}
                defaults={(line) => line.approvedQuantity ?? line.requestedQuantity}
                busy={act.isPending}
                submitLabel={t("inventory.recordHandover")}
                onSubmit={(rows) =>
                  act.mutate(() =>
                    handOverMaterialRequest(
                      tenantId,
                      requestId,
                      rows.map((row) => ({ lineId: row.lineId, handedQuantity: row.quantity })),
                    ),
                  )
                }
              />
            ) : null}
            {(status === "HANDED_OVER" || status === "PARTIALLY_RECEIVED") &&
            can(Permission.inventoryMaterialReceive) &&
            currentUserId === data.request.recipientUserId ? (
              <LineQuantities
                lines={data.lines}
                itemLabels={itemLabels}
                defaults={(line) => {
                  const handed = line.handedOverQuantity ?? "0";
                  const received = line.receivedQuantity ?? "0";
                  const remaining = Math.max(0, Number(handed) - Number(received));
                  return String(remaining || handed);
                }}
                busy={act.isPending}
                submitLabel={t("inventory.confirmReceipt")}
                onSubmit={(rows) =>
                  act.mutate(() =>
                    receiveMaterialRequest(
                      tenantId,
                      requestId,
                      rows.map((row) => ({ lineId: row.lineId, receivedQuantity: row.quantity })),
                    ),
                  )
                }
              />
            ) : null}
            {(status === "RECEIVED" || status === "PARTIALLY_RECEIVED") &&
            can(Permission.inventoryMaterialReturn) &&
            currentUserId === data.request.recipientUserId ? (
              <LineQuantities
                lines={data.lines}
                itemLabels={itemLabels}
                defaults={(line) => {
                  const received = Number(line.receivedQuantity ?? 0);
                  const used = Number(line.usedQuantity ?? 0);
                  const returned = Number(line.returnedQuantity ?? 0);
                  const transferred = Number(line.transferredQuantity ?? 0);
                  const maxReturn = Math.max(0, received - used - returned - transferred);
                  return maxReturn ? String(maxReturn) : "0";
                }}
                busy={act.isPending}
                submitLabel={t("inventory.returnToStore")}
                onSubmit={(rows) =>
                  act.mutate(() =>
                    returnMaterialRequest(
                      tenantId,
                      requestId,
                      rows.map((row) => ({ lineId: row.lineId, returnedQuantity: row.quantity })),
                    ),
                  )
                }
              />
            ) : null}
          </div>
        </div>
      )}
    </DetailDrawer>
  );
}

export function MaterialRequests({
  tenantId,
  items,
  locations,
  itemLabel,
  locationLabel,
  view = "all",
}: {
  tenantId: string;
  items: InventoryItem[];
  locations: StockLocation[];
  itemLabel: (id: string) => string;
  locationLabel: (id: string) => string;
  view?: "all" | "requests" | "materials";
}) {
  const t = useTranslations();
  const { formatDateTime } = useLocaleFormatters();
  const client = useQueryClient();
  const { can } = useTenantPermissions(tenantId);
  const canRead = can(Permission.inventoryMaterialRead);
  const canSubmit = can(Permission.inventoryMaterialRequest);
  const [page, setPage] = useState(0);
  const [statusFilter, setStatusFilter] = useState("");
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [formRevision, setFormRevision] = useState(0);
  const [creating, setCreating] = useState(false);
  const staffFallback = t("inventory.staffMember");

  const members = useQuery({
    queryKey: ["tenant-members", tenantId],
    queryFn: () => listTenantMembers(tenantId),
    enabled: canRead || canSubmit,
  });
  const currentUser = useQuery({
    queryKey: ["users-me"],
    queryFn: currentReviewerId,
    enabled: canRead || canSubmit,
  });
  const memberLabels = useMemo(
    () =>
      new Map(
        (members.data ?? []).map((m) => [
          m.id,
          m.fullName?.trim() || m.email?.trim() || staffFallback,
        ]),
      ),
    [members.data, staffFallback],
  );

  const list = useQuery({
    queryKey: ["inventory", tenantId, "material-requests", page, statusFilter],
    queryFn: () => listMaterialRequests(tenantId, page, 20, statusFilter || undefined),
    enabled: canRead,
  });
  const holdings = useQuery({
    queryKey: ["inventory", tenantId, "material-holdings"],
    queryFn: () => listMaterialHoldings(tenantId),
    enabled: canRead,
  });

  const submit = useMutation({
    mutationFn: async (values: SubmitValues) => {
      const location = locations.find((loc) => loc.id === values.sourceStockLocationId)
        ?? await getStockLocation(tenantId, values.sourceStockLocationId);
      if (!location) throw new Error(t("inventory.unknownStore"));
      if (!currentUser.data) throw new Error(t("inventory.profileNotLoaded"));
      const workOrderId = values.workOrderId?.trim();
      const lines: {
        inventoryItemId: string;
        serialUnitId?: string;
        requestedQuantity: string;
      }[] = [];
      for (const line of values.quantityLines) {
        if (line.inventoryItemId?.trim() && line.requestedQuantity?.trim()) {
          lines.push({
            inventoryItemId: line.inventoryItemId,
            requestedQuantity: line.requestedQuantity,
          });
        }
      }
      for (const line of values.serialLines) {
        if (line.serialInventoryItemId?.trim() && line.serialUnitId?.trim()) {
          lines.push({
            inventoryItemId: line.serialInventoryItemId,
            serialUnitId: line.serialUnitId,
            requestedQuantity: "1",
          });
        }
      }
      await submitMaterialRequest(tenantId, {
        recipientUserId: currentUser.data,
        sourceStockLocationId: values.sourceStockLocationId,
        organizationUnitId: location.organizationUnitId,
        purpose: values.purpose,
        workOrderId: workOrderId && workOrderId.length > 0 ? workOrderId : undefined,
        lines,
      });
    },
    onSuccess: () => {
      setFormRevision((n) => n + 1);
      setCreating(false);
      return Promise.all([
        invalidateInventoryQueries(client, tenantId),
        client.invalidateQueries({ queryKey: ["inventory", tenantId, "material-requests"] }),
        client.invalidateQueries({ queryKey: ["inventory", tenantId, "material-holdings"] }),
      ]);
    },
  });

  if (!canRead && !canSubmit) return null;

  const siteOptions = locations.map((loc) => ({
    value: loc.id,
    label: `${loc.code} · ${loc.name}`,
  }));
  const qtyItemOptions = items
    .filter((i) => !i.tracksSerial)
    .map((i) => ({ value: i.id, label: `${i.itemCode} · ${i.name}` }));
  const serialItemOptions = items
    .filter((i) => i.tracksSerial)
    .map((i) => ({ value: i.id, label: `${i.itemCode} · ${i.name}` }));
  const canBuildRequest = qtyItemOptions.length > 0 || serialItemOptions.length > 0;

  const total = list.data?.totalElements ?? 0;

  const showRequests = view !== "materials";
  const showMaterials = view !== "requests";
  return (
    <>
      {showRequests && canSubmit ? (
        <div className="flex justify-end">
          <button className="control" type="button" onClick={() => { submit.reset(); setCreating(true); }}>{t("inventory.newRequest")}</button>
        </div>
      ) : null}
      {creating && canSubmit ? (
        <DetailDrawer open title={t("inventory.newMaterialRequest")} onClose={() => { if (!submit.isPending) setCreating(false); }}>
          <ErrorAlert message={currentUser.error?.message} onRetry={() => void currentUser.refetch()} />
          {!locations.length ? (
            <p className="text-sm text-slate-600">{t("inventory.noStockLocations")}</p>
          ) : !canBuildRequest ? (
            <p className="text-sm text-slate-600">{t("inventory.noInventoryItems")}</p>
          ) : (
            <MaterialRequestSubmitForm
              formKey={formRevision}
              tenantId={tenantId}
              siteOptions={siteOptions}
              qtyItemOptions={qtyItemOptions}
              serialItemOptions={serialItemOptions}
              locations={locations}
              busy={submit.isPending}
              error={submit.error?.message}
              onSubmit={(values) => submit.mutate(values)}
            />
          )}
        </DetailDrawer>
      ) : null}
      {submit.isSuccess ? <SuccessBanner message={t("inventory.materialRequestSubmitted")} /> : null}
      {canRead ? (
        <>
        {showMaterials && (
        <MaterialCustodyTransfers
          tenantId={tenantId}
          holdings={holdings.data}
          members={members.data ?? []}
          locations={locations}
          currentUserId={currentUser.data}
          itemLabel={itemLabel}
          locationLabel={locationLabel}
        />
        )}
        {showMaterials && (
        <section className="panel space-y-3">
          <h2 className="font-semibold">{t("inventory.myMaterialHoldings")}</h2>
          {holdings.error ? (
            <ErrorAlert message={holdings.error.message} onRetry={() => void holdings.refetch()} />
          ) : holdings.isPending ? (
            <p className="text-sm text-slate-600">{t("inventory.loadingHoldings")}</p>
          ) : (
            <HoldingsSummary holdings={holdings.data} itemLabel={itemLabel} locationLabel={locationLabel} />
          )}
        </section>
        )}
        {showRequests && (
        <section id="material-requests" className="panel space-y-3">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h2 className="font-semibold">{t("inventory.materialRequests")}</h2>
            <select
              className="control"
              aria-label={t("common.filterByStatus")}
              value={statusFilter}
              onChange={(e) => {
                setPage(0);
                setStatusFilter(e.target.value);
              }}
            >
              <option value="">{t("common.allStatuses")}</option>
              {[
                ["SUBMITTED", "inventory.statusSubmitted"],
                ["APPROVED", "inventory.statusApproved"],
                ["REJECTED", "inventory.statusRejected"],
                ["HANDED_OVER", "inventory.statusHandedOver"],
                ["PARTIALLY_RECEIVED", "inventory.statusPartiallyReceived"],
                ["RECEIVED", "inventory.statusReceived"],
                ["CLOSED", "inventory.statusClosed"],
                ["CANCELLED", "inventory.statusCancelled"],
              ].map(([value, labelKey]) => (
                <option key={value} value={value}>
                  {t(labelKey)}
                </option>
              ))}
            </select>
          </div>
          {list.error ? (
            <ErrorAlert message={list.error.message} onRetry={() => void list.refetch()} />
          ) : (
            <DataTable<MaterialRequestSummary>
              data={list.data?.content ?? []}
              loading={list.isPending}
              columns={[
                {
                  accessorKey: "submittedAt",
                  header: t("inventory.submitted"),
                  cell: ({ row }) => formatDateTime(row.original.submittedAt),
                },
                {
                  accessorKey: "purpose",
                  header: t("inventory.purpose"),
                  cell: ({ row }) => purposeLabel(row.original.purpose, t),
                },
                {
                  accessorKey: "itemSummary",
                  header: t("inventory.items"),
                  cell: ({ row }) => row.original.itemSummary ?? "—",
                },
                {
                  accessorKey: "workOrderNumber",
                  header: t("inventory.workOrder"),
                  cell: ({ row }) => row.original.workOrderNumber ?? "—",
                },
                {
                  accessorKey: "status",
                  header: t("common.status"),
                  cell: ({ row }) => <StatusBadge status={row.original.status} />,
                },
                {
                  accessorKey: "recipientUserId",
                  header: t("inventory.recipient"),
                  cell: ({ row }) => memberLabel(row.original.recipientUserId, memberLabels, staffFallback),
                },
                {
                  accessorKey: "sourceStockLocationId",
                  header: t("inventory.store"),
                  cell: ({ row }) => locationLabel(row.original.sourceStockLocationId),
                },
                {
                  id: "open",
                  header: "",
                  cell: ({ row }) => (
                    <button
                      type="button"
                      className="text-sky-800 hover:underline"
                      onClick={() => setSelectedId(row.original.id)}
                    >
                      {t("common.open")}
                    </button>
                  ),
                },
              ]}
              pageSize={20}
              searchable={false}
              serverPage={{
                index: page,
                count: Math.ceil(total / 20),
                total,
                onChange: setPage,
              }}
            />
          )}
        </section>
        )}
        </>
      ) : null}
      {selectedId ? (
        <MaterialRequestDrawer
          tenantId={tenantId}
          requestId={selectedId}
          itemLabels={itemLabel}
          locationLabel={locationLabel}
          memberLabels={memberLabels}
          currentUserId={currentUser.data}
          onClose={() => setSelectedId(null)}
        />
      ) : null}
    </>
  );
}
