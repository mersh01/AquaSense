"use client";

import { AuditTimeline, ErrorAlert, FileUploader, LoadingState, SearchableSelect, SuccessBanner } from "@/components/shared";
import { listInventoryItems, listMaterialHoldings } from "@/lib/api/inventory";
import { listWorkOrderEvidence, recordWorkOrderEvidence } from "@/lib/api/maintenance";
import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useTranslations } from "next-intl";
import { useState } from "react";
import { Controller, useForm, useWatch } from "react-hook-form";
import { z } from "zod";

type Props = {
  tenantId: string;
  id: string;
  assignedTo: string | null;
  upload: boolean;
  issue: boolean;
};
type Translate = (key: string, values?: Record<string, string | number>) => string;

export function FieldEvidence({ manage, ...props }: Props & { manage: boolean }) {
  const t = useTranslations();
  const { tenantId, id } = props;
  const evidence = useQuery({
    queryKey: ["maintenance", tenantId, "evidence", id],
    queryFn: () => listWorkOrderEvidence(tenantId, id),
  });
  return (
    <section className="panel space-y-4">
      <h2 className="font-semibold">{t("maintenance.fieldEvidence")}</h2>
      {evidence.error ? <ErrorAlert message={evidence.error.message} onRetry={() => void evidence.refetch()} />
        : evidence.isPending ? <LoadingState /> : (
          <AuditTimeline emptyMessage={t("maintenance.noFieldEvidence")} events={evidence.data.map((row) => ({
            id: row.id, timestamp: row.recordedAt, actor: row.recordedBy, title: t("maintenance.inspectionRecorded"),
            detail: [row.inspectionNotes, row.installationDetails, ...row.photos.map((photo) => photo.caption || t("maintenance.photoAttached")),
              ...row.partsUsed.map((part) => t("maintenance.issuedPart", {
                quantity: part.quantity, item: part.itemCode ?? part.itemName ?? part.inventoryItemId, movement: part.stockMovementId ?? "—",
              }))]
              .filter(Boolean).join(" · "),
          }))} />
        )}
      {manage && <EvidenceForm {...props} />}
    </section>
  );
}

function schema(t: Translate) {
  return z.object({
    inspectionNotes: z.string().trim().max(8000),
    installationDetails: z.string().trim().max(8000),
    photo: z.string().trim().max(2000),
    item: z.string().optional(), location: z.string().optional(), quantity: z.string().trim().optional(),
  }).superRefine((v, ctx) => {
    if (!v.inspectionNotes && !v.installationDetails && !v.photo && !v.item && !v.location) {
      ctx.addIssue({ code: "custom", path: ["inspectionNotes"], message: t("maintenance.includeEvidence") });
    }
    if (v.item || v.location) {
      if (!v.item || !v.location || !/^\d{1,15}(\.\d{1,3})?$/.test(v.quantity ?? "") || !/[1-9]/.test(v.quantity ?? "")) {
        ctx.addIssue({ code: "custom", path: ["item"], message: t("maintenance.choosePartLocationQty") });
      }
    }
  });
}

function EvidenceForm({ tenantId, id, assignedTo, issue, upload }: Props) {
  const t = useTranslations();
  const client = useQueryClient();
  const [uploading, setUploading] = useState(false);
  const [uploadError, setUploadError] = useState("");
  const [uploadKey, setUploadKey] = useState(0);
  const [previewUrl, setPreviewUrl] = useState<string | null>(null);
  const [photoName, setPhotoName] = useState("");
  const formSchema = schema(t);
  const { register, control, handleSubmit, setValue, reset, formState: { errors } } = useForm<z.infer<typeof formSchema>>({
    resolver: zodResolver(formSchema), defaultValues: { quantity: "1", item: "", location: "" }, shouldUnregister: true,
  });
  const selectedItem = useWatch({ control, name: "item" });
  const items = useQuery({
    queryKey: ["inventory-options", tenantId, "items", ""],
    queryFn: () => listInventoryItems(tenantId, 0, 100), enabled: issue,
  });
  const holdings = useQuery({
    queryKey: ["inventory", tenantId, "material-holdings", assignedTo],
    queryFn: () => listMaterialHoldings(tenantId, assignedTo ?? undefined),
    enabled: issue && Boolean(assignedTo),
  });
  const heldItems = (holdings.data?.quantityHoldings ?? []).filter((holding) => Number(holding.quantityOnHand) > 0);
  const itemOptions = heldItems.map((holding) => {
    const item = items.data?.content.find((row) => row.id === holding.inventoryItemId);
    return {
      value: holding.inventoryItemId,
      label: item ? `${item.itemCode} · ${item.name}` : holding.inventoryItemId,
    };
  });
  const locationOptions = heldItems
    .filter((holding) => holding.inventoryItemId === selectedItem)
    .map((holding) => ({
      value: holding.stockLocationId,
      label: t("maintenance.heldOnHand", { quantity: holding.quantityOnHand }),
    }));
  const save = useMutation({
    mutationFn: (v: z.infer<typeof formSchema>) => recordWorkOrderEvidence(tenantId, id, {
      inspectionNotes: v.inspectionNotes || undefined, installationDetails: v.installationDetails || undefined,
      photos: v.photo ? [{ storageUri: v.photo, caption: "Field photo" }] : undefined,
      partsUsed: issue && v.item && v.location && v.quantity
        ? [{ inventoryItemId: v.item, stockLocationId: v.location, quantity: v.quantity }] : undefined,
    }),
    onSuccess: async () => {
      reset();
      setUploadError("");
      setPreviewUrl((current) => {
        if (current) URL.revokeObjectURL(current);
        return null;
      });
      setPhotoName("");
      setUploadKey((key) => key + 1);
      await Promise.all([
        client.invalidateQueries({ queryKey: ["maintenance", tenantId, "evidence", id] }),
        client.invalidateQueries({ queryKey: ["inventory", tenantId] }),
      ]);
    },
  });
  return (
    <form className="space-y-3" onSubmit={handleSubmit((v) => { if (!uploading && !save.isPending) save.mutate(v); })}>
      <h3 className="font-medium">{t("maintenance.recordFieldEvidence")}</h3>
      <ErrorAlert message={save.error?.message ?? Object.values(errors)[0]?.message} />
      <SuccessBanner message={save.isSuccess ? t("maintenance.evidenceSaved") : null} />
      <fieldset disabled={save.isPending || uploading} className="grid gap-3 text-sm sm:grid-cols-2">
        <label>{t("maintenance.inspectionNotes")}<textarea className="control w-full" {...register("inspectionNotes")} /></label>
        <label>{t("maintenance.installationDetails")}<textarea className="control w-full" {...register("installationDetails")} /></label>
        <input type="hidden" {...register("photo")} />
        {upload && (
          <div onChangeCapture={(event) => {
            if (event.target instanceof HTMLInputElement && event.target.files?.[0]) {
              const file = event.target.files[0];
              setUploading(true);
              setUploadError("");
              setValue("photo", "");
              setPhotoName(file.name);
              setPreviewUrl((current) => {
                if (current && typeof URL.revokeObjectURL === "function") URL.revokeObjectURL(current);
                return typeof URL.createObjectURL === "function" ? URL.createObjectURL(file) : null;
              });
            }
          }}>
            <FileUploader key={uploadKey} tenantId={tenantId} accept="image/jpeg,image/png,image/webp" label={t("maintenance.uploadPhoto")}
              onUploaded={(file) => { setValue("photo", file.storageUri); setPhotoName(file.originalFilename); setUploading(false); }}
              onError={(message) => { setUploading(false); setUploadError(message); setUploadKey((key) => key + 1); }} />
            <ErrorAlert message={uploadError} />
            {previewUrl ? (
              <figure className="mt-2">
                <img src={previewUrl} alt={photoName || t("maintenance.uploadedPhoto")} className="max-h-40 rounded-md border border-slate-200" />
                <figcaption className="mt-1 text-xs text-slate-600">{photoName || t("maintenance.uploadedPhoto")}</figcaption>
              </figure>
            ) : photoName ? (
              <p className="mt-2 text-xs text-slate-600">{photoName}</p>
            ) : null}
          </div>
        )}
        {issue && (
          <>
            <ErrorAlert message={items.error?.message ?? holdings.error?.message} />
            {!assignedTo ? (
              <p className="sm:col-span-2">{t("maintenance.assignBeforeIssuing")}</p>
            ) : (
              <>
                <p className="sm:col-span-2">{t("maintenance.savingPartIssues")}</p>
                <label>{t("maintenance.partOptional")}
                  <Controller
                    control={control}
                    name="item"
                    render={({ field }) => (
                      <SearchableSelect
                        options={itemOptions}
                        value={field.value || null}
                        onChange={(value) => {
                          field.onChange(value ?? "");
                          setValue("location", "");
                        }}
                        placeholder={t("maintenance.chooseHeldPart")}
                      />
                    )}
                  />
                </label>
                <label>{t("maintenance.fromHolding")}
                  <Controller
                    control={control}
                    name="location"
                    render={({ field }) => (
                      <SearchableSelect
                        options={locationOptions}
                        value={field.value || null}
                        onChange={(value) => field.onChange(value ?? "")}
                        placeholder={t("maintenance.chooseTechnicianHolding")}
                        disabled={!selectedItem}
                      />
                    )}
                  />
                </label>
                <label>{t("common.quantity")}<input className="control w-full" {...register("quantity")} /></label>
              </>
            )}
          </>
        )}
      </fieldset>
      <button className="control" disabled={save.isPending || uploading}>{t("maintenance.saveEvidence")}</button>
    </form>
  );
}
