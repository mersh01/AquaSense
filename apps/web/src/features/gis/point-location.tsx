import { AuditTimeline, DetailDrawer, DynamicForm, ErrorAlert, LoadingState, SuccessBanner } from "@/components/shared";
import {
  createGeographicAsset, listAssetLocationHistory, updateGeographicAssetLocation, type GeographicAsset,
} from "@/lib/api/gis";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { z } from "zod";

const coordinates = { latitude: z.number().min(-90).max(90), longitude: z.number().min(-180).max(180) };
const createSchema = z.object({
  ...coordinates, name: z.string().trim().min(1).max(200),
  assetType: z.enum(["METER", "CUSTOMER", "INFRASTRUCTURE", "WORK_ORDER", "SERVICE_CONNECTION", "OTHER"]),
});
const correctionSchema = z.object({
  correctedLatitude: coordinates.latitude, correctedLongitude: coordinates.longitude,
  locationSource: z.enum(["GPS", "FIELD_SURVEY", "MANUAL", "GEOCODE"]),
  accuracy: z.string().trim().regex(/^(\d{1,8}(\.\d{1,2})?)?$/, "Use meters with up to two decimal places."),
  notes: z.string().trim().max(500),
});

export function CreatePoint({ tenantId, unit }: { tenantId: string; unit: string }) {
  const client = useQueryClient();
  const create = useMutation({
    mutationFn: (values: z.infer<typeof createSchema>) => createGeographicAsset(tenantId, {
      ...values, organizationUnitId: unit, geometryType: "POINT", locationSource: "MANUAL",
    }),
    onSuccess: () => client.invalidateQueries({ queryKey: ["gis", tenantId] }),
  });
  return (
    <details>
      <summary className="cursor-pointer text-sm text-sky-800">New point asset</summary>
      <ErrorAlert message={create.error?.message} />
      <SuccessBanner message={create.isSuccess ? `Added ${create.data.name}.` : null} />
      <DynamicForm key={create.data?.id} schema={createSchema} defaultValues={{ assetType: "METER" }}
        className="mt-4" busy={create.isPending} submitLabel="Add point asset" onSubmit={(values) => create.mutate(values)}
        fields={[
          { name: "name", label: "Asset name", type: "text" },
          { name: "assetType", label: "Asset type", type: "select",
            options: createSchema.shape.assetType.options.map((value) => ({ value, label: value.replace("_", " ") })) },
          { name: "latitude", label: "Latitude", type: "number", step: "any" },
          { name: "longitude", label: "Longitude", type: "number", step: "any" },
        ]} />
    </details>
  );
}

export function AssetHistory({ tenantId, asset, manage, close }: {
  tenantId: string; asset: GeographicAsset; manage: boolean; close: () => void;
}) {
  const client = useQueryClient();
  const [page, setPage] = useState(0);
  const history = useQuery({
    queryKey: ["gis", tenantId, "history", asset.id, page],
    queryFn: () => listAssetLocationHistory(tenantId, asset.id, page),
  });
  const correction = useMutation({
    mutationFn: (v: z.infer<typeof correctionSchema>) => updateGeographicAssetLocation(tenantId, asset.id, {
      latitude: v.correctedLatitude, longitude: v.correctedLongitude, locationSource: v.locationSource,
      accuracyMeters: v.accuracy ? Number(v.accuracy) : undefined, notes: v.notes || undefined, changeKind: "CORRECTION",
    }),
    onSuccess: () => {
      setPage(0);
      return client.invalidateQueries({ queryKey: ["gis", tenantId] });
    },
  });
  return (
    <DetailDrawer open title="Location history" subtitle={asset.name} onClose={() => { if (!correction.isPending) close(); }}>
      <div className="space-y-5">
        {manage && asset.geometryType === "POINT" && (
          <>
            <h3 className="font-semibold">Correct point location</h3>
            <ErrorAlert message={correction.error?.message} />
            <SuccessBanner message={correction.isSuccess ? "Location corrected." : null} />
            <DynamicForm<z.infer<typeof correctionSchema>> key={`${asset.latitude},${asset.longitude},${asset.accuracyMeters}`} schema={correctionSchema}
              defaultValues={{
                correctedLatitude: asset.latitude ?? undefined, correctedLongitude: asset.longitude ?? undefined,
                locationSource: "FIELD_SURVEY", accuracy: String(asset.accuracyMeters ?? ""),
              }}
              busy={correction.isPending} submitLabel="Save correction" onSubmit={(v) => correction.mutate(v)} fields={[
                { name: "correctedLatitude", label: "Latitude", type: "number", step: "any" },
                { name: "correctedLongitude", label: "Longitude", type: "number", step: "any" },
                { name: "locationSource", type: "select", label: "Source",
                  options: correctionSchema.shape.locationSource.options.map((value) => ({ value, label: value.replace("_", " ") })) },
                { name: "accuracy", label: "Accuracy (m)", type: "text" },
                { name: "notes", label: "Notes", type: "textarea", colSpan: 2 },
              ]} />
          </>
        )}
        {history.error ? <ErrorAlert message={history.error.message} onRetry={() => void history.refetch()} />
          : history.isPending ? <LoadingState /> : (
            <AuditTimeline emptyMessage="No location changes recorded." events={history.data.content.map((h) => ({
              id: h.id, title: h.changeKind, timestamp: h.changedAt, actor: h.changedByUserId,
              detail: [
                h.latitude != null && h.longitude != null ? `${h.latitude}, ${h.longitude}` : null,
                h.accuracyMeters != null ? `±${h.accuracyMeters}m` : null, h.locationSource, h.notes,
              ].filter(Boolean).join(" · "),
            }))} />
          )}
        {(page > 0 || (history.data?.totalPages ?? 0) > 1) && (
          <div className="flex gap-3">
            <button className="control" disabled={!page} onClick={() => setPage(page - 1)}>Newer</button>
            <button className="control" disabled={page + 1 >= (history.data?.totalPages ?? 0)}
              onClick={() => setPage(page + 1)}>Older</button>
          </div>
        )}
      </div>
    </DetailDrawer>
  );
}
