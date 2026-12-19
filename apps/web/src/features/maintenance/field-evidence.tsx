import { AuditTimeline, ErrorAlert, FileUploader, LoadingState, SuccessBanner } from "@/components/shared";
import { listInventoryItems, listStockLocations } from "@/lib/api/inventory";
import { listWorkOrderEvidence, recordWorkOrderEvidence } from "@/lib/api/maintenance";
import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useForm } from "react-hook-form";
import { z } from "zod";

type Props = { tenantId: string; id: string; upload: boolean; issue: boolean };

export function FieldEvidence({ manage, ...props }: Props & { manage: boolean }) {
  const { tenantId, id } = props;
  const evidence = useQuery({
    queryKey: ["maintenance", tenantId, "evidence", id],
    queryFn: () => listWorkOrderEvidence(tenantId, id),
  });
  return (
    <section className="panel space-y-4">
      <h2 className="font-semibold">Field evidence</h2>
      {evidence.error ? <ErrorAlert message={evidence.error.message} onRetry={() => void evidence.refetch()} />
        : evidence.isPending ? <LoadingState /> : (
          <AuditTimeline emptyMessage="No field evidence recorded." events={evidence.data.map((row) => ({
            id: row.id, timestamp: row.recordedAt, actor: row.recordedBy, title: "Inspection recorded",
            detail: [row.inspectionNotes, row.installationDetails, ...row.photos.map((photo) => photo.storageUri),
              ...row.partsUsed.map((part) => `Issued ${part.quantity} × ${part.inventoryItemId} · movement ${part.stockMovementId ?? "—"}`)]
              .filter(Boolean).join(" · "),
          }))} />
        )}
      {manage && <EvidenceForm {...props} />}
    </section>
  );
}

const schema = z.object({
  inspectionNotes: z.string().trim().max(8000),
  installationDetails: z.string().trim().max(8000),
  photo: z.string().trim().max(2000),
  item: z.string().optional(), location: z.string().optional(), quantity: z.string().trim().optional(),
}).superRefine((v, ctx) => {
  if (!v.inspectionNotes && !v.installationDetails && !v.photo && !v.item && !v.location) {
    ctx.addIssue({ code: "custom", path: ["inspectionNotes"], message: "Include notes, a photo or a part." });
  }
  if (v.item || v.location) {
    if (!v.item || !v.location || !/^\d{1,15}(\.\d{1,3})?$/.test(v.quantity ?? "") || !/[1-9]/.test(v.quantity ?? "")) {
      ctx.addIssue({ code: "custom", path: ["item"], message: "Choose a part, location and positive quantity (up to three decimal places)." });
    }
  }
});

function EvidenceForm({ tenantId, id, issue, upload }: Props) {
  const client = useQueryClient();
  const [uploading, setUploading] = useState(false);
  const [uploadError, setUploadError] = useState("");
  const [uploadKey, setUploadKey] = useState(0);
  const { register, handleSubmit, setValue, reset, formState: { errors } } = useForm<z.infer<typeof schema>>({
    resolver: zodResolver(schema), defaultValues: { quantity: "1" }, shouldUnregister: true,
  });
  const items = useQuery({
    queryKey: ["inventory-options", tenantId, "items", ""],
    queryFn: () => listInventoryItems(tenantId, 0, 100), enabled: issue,
  });
  const locations = useQuery({
    queryKey: ["inventory-options", tenantId, "locations", ""],
    queryFn: () => listStockLocations(tenantId, 0, 100), enabled: issue,
  });
  const save = useMutation({
    mutationFn: (v: z.infer<typeof schema>) => recordWorkOrderEvidence(tenantId, id, {
      inspectionNotes: v.inspectionNotes || undefined, installationDetails: v.installationDetails || undefined,
      photos: v.photo ? [{ storageUri: v.photo, caption: "Field photo" }] : undefined,
      partsUsed: issue && v.item && v.location && v.quantity
        ? [{ inventoryItemId: v.item, stockLocationId: v.location, quantity: v.quantity }] : undefined,
    }),
    onSuccess: async () => {
      reset();
      setUploadError("");
      setUploadKey((key) => key + 1);
      await Promise.all([
        client.invalidateQueries({ queryKey: ["maintenance", tenantId, "evidence", id] }),
        client.invalidateQueries({ queryKey: ["inventory", tenantId] }),
      ]);
    },
  });
  return (
    <form className="space-y-3" onSubmit={handleSubmit((v) => { if (!uploading && !save.isPending) save.mutate(v); })}>
      <h3 className="font-medium">Record field evidence</h3>
      <ErrorAlert message={save.error?.message ?? Object.values(errors)[0]?.message} />
      <SuccessBanner message={save.isSuccess ? "Evidence saved." : null} />
      <fieldset disabled={save.isPending || uploading} className="grid gap-3 text-sm sm:grid-cols-2">
        <label>Inspection notes<textarea className="control w-full" {...register("inspectionNotes")} /></label>
        <label>Installation details<textarea className="control w-full" {...register("installationDetails")} /></label>
        <label>Photo storage URI (optional)
          <input className="control w-full" placeholder="aquasense-file://…" {...register("photo")} />
        </label>
        {upload && (
          <div onChangeCapture={(event) => {
            if (event.target instanceof HTMLInputElement && event.target.files?.length) {
              setUploading(true);
              setUploadError("");
              setValue("photo", "");
            }
          }}>
            <FileUploader key={uploadKey} tenantId={tenantId} accept="image/jpeg,image/png,image/webp" label="Upload photo"
              onUploaded={(file) => { setValue("photo", file.storageUri); setUploading(false); }}
              onError={(message) => { setUploading(false); setUploadError(message); setUploadKey((key) => key + 1); }} />
            <ErrorAlert message={uploadError} />
          </div>
        )}
        {issue && (
          <>
            <ErrorAlert message={items.error?.message ?? locations.error?.message} />
            <p className="sm:col-span-2">Saving a part issues stock automatically.</p>
            <label>Part (optional)
              <select className="control w-full" {...register("item")}>
                <option value="">None</option>
                {items.data?.content.filter((i) => !i.tracksSerial && i.status === "ACTIVE")
                  .map((i) => <option key={i.id} value={i.id}>{i.itemCode} · {i.name}</option>)}
              </select>
            </label>
            <label>From location
              <select className="control w-full" {...register("location")}>
                <option value="">None</option>
                {locations.data?.content.filter((s) => s.status === "ACTIVE")
                  .map((s) => <option key={s.id} value={s.id}>{s.code} · {s.name}</option>)}
              </select>
            </label>
            <label>Quantity<input className="control w-full" {...register("quantity")} /></label>
          </>
        )}
      </fieldset>
      <button className="control" disabled={save.isPending || uploading}>Save evidence</button>
    </form>
  );
}
