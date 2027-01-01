"use client";

import { DataTable, DetailDrawer, ErrorAlert, StatusBadge, SuccessBanner } from "@/components/shared";
import {
  acceptMaterialTransfer,
  cancelMaterialTransfer,
  listMaterialTransfers,
  rejectMaterialTransfer,
  returnMaterialHoldings,
  submitMaterialTransfer,
  type MaterialCustodyTransferSummary,
  type MaterialHoldings,
  type StockLocation,
} from "@/lib/api/inventory";
import type { TenantMemberSummary } from "@/lib/api/roles";
import { useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { useLocaleFormatters } from "@/i18n/format";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useTranslations } from "next-intl";
import { useMemo, useState } from "react";
import { stockQuantity } from "./stock-quantity";

function memberName(id: string, members: TenantMemberSummary[], fallback: string) {
  const member = members.find((row) => row.id === id);
  return member?.fullName?.trim() || member?.email?.trim() || fallback;
}

export function MaterialCustodyTransfers({
  tenantId,
  holdings,
  members,
  locations,
  currentUserId,
  itemLabel,
  locationLabel,
}: {
  tenantId: string;
  holdings: MaterialHoldings | undefined;
  members: TenantMemberSummary[];
  locations: StockLocation[];
  currentUserId?: string;
  itemLabel: (id: string) => string;
  locationLabel: (id: string) => string;
}) {
  const t = useTranslations();
  const { formatDateTime } = useLocaleFormatters();
  const client = useQueryClient();
  const { can } = useTenantPermissions(tenantId);
  const canRequest = can(Permission.inventoryMaterialRequest);
  const canReceive = can(Permission.inventoryMaterialReceive);
  const canReturn = can(Permission.inventoryMaterialReturn);
  const [toUserId, setToUserId] = useState("");
  const [itemId, setItemId] = useState("");
  const [serialUnitId, setSerialUnitId] = useState("");
  const [quantity, setQuantity] = useState("");
  const [returnWarehouseId, setReturnWarehouseId] = useState("");
  const [returnItemId, setReturnItemId] = useState("");
  const [returnSerialId, setReturnSerialId] = useState("");
  const [returnQuantity, setReturnQuantity] = useState("");
  const [transferOpen, setTransferOpen] = useState(false);
  const [returnOpen, setReturnOpen] = useState(false);
  const staffFallback = t("inventory.staffMember");
  const transfers = useQuery({
    queryKey: ["inventory", tenantId, "material-transfers"],
    queryFn: () => listMaterialTransfers(tenantId, 0, 50),
  });
  const invalidate = () =>
    Promise.all([
      client.invalidateQueries({ queryKey: ["inventory", tenantId, "material-transfers"] }),
      client.invalidateQueries({ queryKey: ["inventory", tenantId, "material-holdings"] }),
    ]);
  const submit = useMutation({
    mutationFn: () => {
      const serial = holdings?.serialHoldings.find((unit) => unit.serialUnitId === serialUnitId);
      const lines = serial
        ? [{ inventoryItemId: serial.inventoryItemId, serialUnitId: serial.serialUnitId, quantity: "1" }]
        : [{ inventoryItemId: itemId, quantity }];
      return submitMaterialTransfer(tenantId, { toUserId, lines });
    },
    onSuccess: () => {
      setQuantity("");
      setSerialUnitId("");
      return invalidate();
    },
  });
  const act = useMutation({
    mutationFn: (action: () => Promise<unknown>) => action(),
    onSuccess: () => invalidate(),
  });
  const giveBack = useMutation({
    mutationFn: () => {
      const serial = holdings?.serialHoldings.find((unit) => unit.serialUnitId === returnSerialId);
      return returnMaterialHoldings(tenantId, {
        warehouseLocationId: returnWarehouseId,
        inventoryItemId: serial?.inventoryItemId ?? returnItemId,
        serialUnitId: serial?.serialUnitId,
        quantity: serial ? "1" : returnQuantity,
      });
    },
    onSuccess: () => {
      setReturnQuantity("");
      setReturnSerialId("");
      return invalidate();
    },
  });

  const recipients = members.filter((member) => member.id !== currentUserId);
  const quantityOptions = (holdings?.quantityHoldings ?? []).filter((line) => {
    const available = Number(line.quantityOnHand) - Number(line.quantityReserved ?? 0);
    return available > 0;
  });
  const serialOptions = (holdings?.serialHoldings ?? []).filter((unit) => unit.status === "IN_STOCK");
  const rows = transfers.data?.content;
  const incoming = useMemo(
    () => (rows ?? []).filter((row) => row.status === "PENDING" && row.toUserId === currentUserId),
    [rows, currentUserId],
  );

  const canSubmitTransfer = Boolean(
    toUserId && (serialUnitId || (itemId && stockQuantity.safeParse(quantity).success && /[1-9]/.test(quantity))),
  );
  const canSubmitReturn = Boolean(
    returnWarehouseId &&
      (returnSerialId ||
        (returnItemId && stockQuantity.safeParse(returnQuantity).success && /[1-9]/.test(returnQuantity))),
  );

  return (
    <>
      {canRequest ? (
        <div className="flex flex-wrap justify-end gap-2">
          <button className="control" type="button" onClick={() => setTransferOpen(true)}>{t("inventory.transfer")}</button>
          {canReturn ? <button className="control" type="button" onClick={() => setReturnOpen(true)}>{t("inventory.returnToStore")}</button> : null}
        </div>
      ) : canReturn ? (
        <div className="flex justify-end">
          <button className="control" type="button" onClick={() => setReturnOpen(true)}>{t("inventory.returnToStore")}</button>
        </div>
      ) : null}
      {canRequest && transferOpen ? (
        <DetailDrawer open title={t("inventory.transfer")} onClose={() => { if (!submit.isPending) setTransferOpen(false); }}>
          <ErrorAlert message={submit.error?.message} />
          {submit.isSuccess ? <SuccessBanner message={t("inventory.transferSent")} /> : null}
          {!quantityOptions.length && !serialOptions.length ? (
            <p className="text-sm text-slate-600">{t("inventory.noHeldMaterial")}</p>
          ) : (
            <form
              className="grid gap-3 sm:grid-cols-2"
              onSubmit={(event) => {
                event.preventDefault();
                if (canSubmitTransfer) submit.mutate();
              }}
            >
              <label className="sm:col-span-2 text-sm">
                {t("inventory.recipient")}
                <select className="control mt-1 w-full" value={toUserId} onChange={(e) => setToUserId(e.target.value)}>
                  <option value="">{t("common.selectEllipsis")}</option>
                  {recipients.map((member) => (
                    <option key={member.id} value={member.id}>
                      {member.fullName?.trim() || member.email?.trim() || staffFallback}
                    </option>
                  ))}
                </select>
              </label>
              <label className="text-sm">
                {t("inventory.quantityItem")}
                <select
                  className="control mt-1 w-full"
                  value={itemId}
                  onChange={(e) => {
                    setItemId(e.target.value);
                    setSerialUnitId("");
                  }}
                >
                  <option value="">{t("common.none")}</option>
                  {quantityOptions.map((line) => (
                    <option key={line.inventoryItemId} value={line.inventoryItemId}>
                      {itemLabel(line.inventoryItemId)} · {t("inventory.availableQuantity", {
                        quantity: Number(line.quantityOnHand) - Number(line.quantityReserved ?? 0),
                      })}
                    </option>
                  ))}
                </select>
              </label>
              <label className="text-sm">
                {t("common.quantity")}
                <input
                  className="control mt-1 w-full"
                  value={quantity}
                  disabled={!itemId}
                  onChange={(e) => setQuantity(e.target.value)}
                />
              </label>
              <label className="sm:col-span-2 text-sm">
                {t("inventory.orSerialUnit")}
                <select
                  className="control mt-1 w-full"
                  value={serialUnitId}
                  onChange={(e) => {
                    setSerialUnitId(e.target.value);
                    setItemId("");
                    setQuantity("");
                  }}
                >
                  <option value="">{t("common.none")}</option>
                  {serialOptions.map((unit) => (
                    <option key={unit.serialUnitId} value={unit.serialUnitId}>
                      {itemLabel(unit.inventoryItemId)} · {unit.serialNumber}
                    </option>
                  ))}
                </select>
              </label>
              <button className="btn sm:col-span-2" type="submit" disabled={!canSubmitTransfer || submit.isPending}>
                {t("inventory.sendTransfer")}
              </button>
            </form>
          )}
        </DetailDrawer>
      ) : null}

      {canReturn && returnOpen ? (
        <DetailDrawer open title={t("inventory.returnToStore")} onClose={() => { if (!giveBack.isPending) setReturnOpen(false); }}>
          <ErrorAlert message={giveBack.error?.message} />
          {giveBack.isSuccess ? <SuccessBanner message={t("inventory.materialReturned")} /> : null}
          {!quantityOptions.length && !serialOptions.length ? (
            <p className="text-sm text-slate-600">{t("inventory.nothingToReturn")}</p>
          ) : (
            <form
              className="grid gap-3 sm:grid-cols-2"
              onSubmit={(event) => {
                event.preventDefault();
                if (canSubmitReturn) giveBack.mutate();
              }}
            >
              <label className="sm:col-span-2 text-sm">
                {t("inventory.store")}
                <select
                  className="control mt-1 w-full"
                  value={returnWarehouseId}
                  onChange={(e) => setReturnWarehouseId(e.target.value)}
                >
                  <option value="">{t("common.selectEllipsis")}</option>
                  {locations.map((location) => (
                    <option key={location.id} value={location.id}>
                      {locationLabel(location.id)}
                    </option>
                  ))}
                </select>
              </label>
              <label className="text-sm">
                {t("inventory.quantityItem")}
                <select
                  className="control mt-1 w-full"
                  value={returnItemId}
                  onChange={(e) => {
                    setReturnItemId(e.target.value);
                    setReturnSerialId("");
                  }}
                >
                  <option value="">{t("common.none")}</option>
                  {quantityOptions.map((line) => (
                    <option key={line.inventoryItemId} value={line.inventoryItemId}>
                      {itemLabel(line.inventoryItemId)} · {t("inventory.availableQuantity", {
                        quantity: Number(line.quantityOnHand) - Number(line.quantityReserved ?? 0),
                      })}
                    </option>
                  ))}
                </select>
              </label>
              <label className="text-sm">
                {t("common.quantity")}
                <input
                  className="control mt-1 w-full"
                  value={returnQuantity}
                  disabled={!returnItemId}
                  onChange={(e) => setReturnQuantity(e.target.value)}
                />
              </label>
              <label className="sm:col-span-2 text-sm">
                {t("inventory.orSerialUnit")}
                <select
                  className="control mt-1 w-full"
                  value={returnSerialId}
                  onChange={(e) => {
                    setReturnSerialId(e.target.value);
                    setReturnItemId("");
                    setReturnQuantity("");
                  }}
                >
                  <option value="">{t("common.none")}</option>
                  {serialOptions.map((unit) => (
                    <option key={unit.serialUnitId} value={unit.serialUnitId}>
                      {itemLabel(unit.inventoryItemId)} · {unit.serialNumber}
                    </option>
                  ))}
                </select>
              </label>
              <button className="btn sm:col-span-2" type="submit" disabled={!canSubmitReturn || giveBack.isPending}>
                {t("inventory.returnToStore")}
              </button>
            </form>
          )}
        </DetailDrawer>
      ) : null}

      {incoming.length ? (
        <section className="panel space-y-3">
          <h2 className="font-semibold">{t("inventory.incomingTransfers")}</h2>
          <ErrorAlert message={act.error?.message} />
          <ul className="space-y-2 text-sm">
            {incoming.map((row) => (
              <li key={row.id} className="flex flex-wrap items-center justify-between gap-2 rounded border border-slate-200 p-3">
                <span>
                  {t("inventory.fromSender", { name: memberName(row.fromUserId, members, staffFallback), when: formatDateTime(row.submittedAt) })}
                </span>
                {canReceive ? (
                  <span className="flex gap-2">
                    <button
                      type="button"
                      className="control primary"
                      disabled={act.isPending}
                      onClick={() => act.mutate(() => acceptMaterialTransfer(tenantId, row.id))}
                    >
                      {t("common.accept")}
                    </button>
                    <button
                      type="button"
                      className="control"
                      disabled={act.isPending}
                      onClick={() => act.mutate(() => rejectMaterialTransfer(tenantId, row.id))}
                    >
                      {t("common.reject")}
                    </button>
                  </span>
                ) : null}
              </li>
            ))}
          </ul>
        </section>
      ) : null}

      <section className="panel space-y-3">
        <h2 className="font-semibold">{t("inventory.custodyTransfers")}</h2>
        {transfers.error ? (
          <ErrorAlert message={transfers.error.message} onRetry={() => void transfers.refetch()} />
        ) : (
          <DataTable<MaterialCustodyTransferSummary>
            data={rows ?? []}
            loading={transfers.isPending}
            searchable={false}
            columns={[
              {
                accessorKey: "submittedAt",
                header: t("inventory.sent"),
                cell: ({ row }) => formatDateTime(row.original.submittedAt),
              },
              {
                accessorKey: "fromUserId",
                header: t("common.from"),
                cell: ({ row }) => memberName(row.original.fromUserId, members, staffFallback),
              },
              {
                accessorKey: "toUserId",
                header: t("common.to"),
                cell: ({ row }) => memberName(row.original.toUserId, members, staffFallback),
              },
              {
                accessorKey: "status",
                header: t("common.status"),
                cell: ({ row }) => <StatusBadge status={row.original.status} />,
              },
              {
                id: "actions",
                header: "",
                cell: ({ row }) =>
                  row.original.status === "PENDING" && row.original.fromUserId === currentUserId && canRequest ? (
                    <button
                      type="button"
                      className="text-sky-800 hover:underline"
                      disabled={act.isPending}
                      onClick={() => act.mutate(() => cancelMaterialTransfer(tenantId, row.original.id))}
                    >
                      {t("common.cancel")}
                    </button>
                  ) : null,
              },
            ]}
          />
        )}
      </section>
    </>
  );
}
