import { ConfirmationDialog, ErrorAlert, LoadingState, StatusBadge, SuccessBanner } from "@/components/shared";
import { getFieldReview, getFieldReviewPhoto, processFieldReview, type FieldReview } from "@/lib/api/maintenance";
import { formatDateTime } from "@/lib/utils";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import Image from "next/image";
import { useEffect, useState } from "react";

type Props = { tenantId: string; workOrderId: string; canProcessMeter: boolean };
const reviewKey = (tenantId: string, workOrderId: string) => ["maintenance", tenantId, "field-review", workOrderId];

export function FieldReviewPanel(props: Props) {
  const { tenantId, workOrderId } = props;
  const review = useQuery({
    queryKey: reviewKey(tenantId, workOrderId),
    queryFn: ({ signal }) => getFieldReview(tenantId, workOrderId, signal),
    retry: false,
  });
  if (review.isPending) return <LoadingState label="Checking for field submissions…" />;
  if (review.error) {
    return <ErrorAlert message={`Could not load field review: ${review.error.message}`} onRetry={() => void review.refetch()} />;
  }
  if (!review.data) return null;
  if (review.data.workOrderId && review.data.workOrderId !== workOrderId) {
    return <ErrorAlert message="The field submission does not match this work order." />;
  }
  return <Submission key={review.data.id} {...props} review={review.data} />;
}

function Submission({ tenantId, workOrderId, canProcessMeter, review }: Props & { review: FieldReview }) {
  const client = useQueryClient();
  const [confirm, setConfirm] = useState(false);
  const [photo, setPhoto] = useState<number | null>(null);
  const meter = review.issueType === "METER_INSTALLATION" || review.issueType === "METER_REPLACEMENT";
  const canProcess = review.status === "APPROVED" && review.issueType && (!meter || canProcessMeter);
  const process = useMutation({
    mutationFn: (reviewId: string) => processFieldReview(tenantId, workOrderId, reviewId),
    retry: false,
    onSettled: async (updated) => {
      setConfirm(false);
      // Keep the POST result on success. On conflict or a lost response, reload the review too.
      if (updated) {
        const queryKey = reviewKey(tenantId, workOrderId);
        await client.cancelQueries({ queryKey });
        client.setQueryData(queryKey, updated);
      }
      await Promise.all([
        client.invalidateQueries({
          queryKey: ["maintenance", tenantId],
          predicate: ({ queryKey }) => !updated || queryKey[2] !== "field-review",
        }),
        ...(meter ? ["devices", "installations", "inventory", "telemetry", "consumption"] : [])
          .map((resource) => client.invalidateQueries({ queryKey: [resource, tenantId] })),
      ]);
    },
  });

  const { id, photoCount } = review;
  return (
    <section className="panel space-y-4" aria-label="Mobile field review">
      <div className="flex flex-wrap items-center gap-3">
        <h2 className="font-semibold">Mobile field review</h2>
        <StatusBadge status={review.status} />
      </div>
      <dl className="grid gap-4 text-sm sm:grid-cols-2 lg:grid-cols-3">
        {Object.entries({
          Issue: review.issueType?.replaceAll("_", " "), Submitted: formatDateTime(review.submittedAt),
          Decided: review.decidedAt && formatDateTime(review.decidedAt), "Decision reason": review.reason,
          "Serial number": review.serialNumber, Model: review.model, Reading: review.reading,
          "Previous reading": review.oldReading, "Reading status": review.readingStatus?.replaceAll("_", " "),
          Measured: review.measuredAt && formatDateTime(review.measuredAt), "Replacement reason": review.replacementReason,
          Latitude: review.latitude, Longitude: review.longitude, Notes: review.notes,
        }).map(([label, value]) => value != null && (
          <div key={label}><dt className="text-slate-500">{label}</dt><dd className="whitespace-pre-wrap">{value}</dd></div>
        ))}
      </dl>
      {id && photoCount != null && photoCount > 0 && (
        <>
          <div className="flex flex-wrap gap-2">
            {Array.from({ length: photoCount }, (_, index) => (
              <button key={index} className="control" aria-expanded={photo === index}
                onClick={() => setPhoto(photo === index ? null : index)}>
                {photo === index ? "Hide" : "View"} photo {index + 1}
              </button>
            ))}
          </div>
          {photo != null && photo < photoCount && (
            <PhotoPreview key={photo} tenantId={tenantId} workOrderId={workOrderId} reviewId={id} index={photo} />
          )}
        </>
      )}
      <ErrorAlert message={process.error?.message} />
      <SuccessBanner message={process.isSuccess && review.status === "PROCESSED" ? "Field submission processed." : null} />
      {id && canProcess && (
        <>
          <button className="control" disabled={process.isPending} onClick={() => setConfirm(true)}>
            Process submission
          </button>
          <ConfirmationDialog open={confirm} title="Process approved field submission?"
            description={meter
              ? "Apply this approved meter change to device, inventory and reading records for this work order."
              : "Apply this approved field submission to the work order."}
            confirmLabel="Confirm processing" busy={process.isPending}
            onCancel={() => setConfirm(false)} onConfirm={() => process.mutate(id)} />
        </>
      )}
    </section>
  );
}

function PhotoPreview({ tenantId, workOrderId, reviewId, index }: {
  tenantId: string; workOrderId: string; reviewId: string; index: number;
}) {
  const photo = useQuery({
    queryKey: ["field-photo", tenantId, workOrderId, reviewId, index],
    queryFn: ({ signal }) => getFieldReviewPhoto(tenantId, workOrderId, reviewId, index, signal),
    gcTime: 0, retry: false, refetchOnWindowFocus: false,
  });
  const [url, setUrl] = useState<string>();
  const [failed, setFailed] = useState(false);
  useEffect(() => {
    if (!photo.data) return;
    const src = URL.createObjectURL(photo.data);
    setUrl(src);
    setFailed(false);
    return () => URL.revokeObjectURL(src);
  }, [photo.data]);
  if (photo.error || failed) {
    return <ErrorAlert message={photo.error?.message ?? "Could not display photo."} onRetry={() => void photo.refetch()} />;
  }
  return url ? (
    <Image unoptimized src={url} alt={`Field evidence photo ${index + 1}`} width={800} height={600}
      className="max-h-96 w-auto max-w-full object-contain" onError={() => setFailed(true)} />
  ) : <LoadingState label="Loading photo…" />;
}
