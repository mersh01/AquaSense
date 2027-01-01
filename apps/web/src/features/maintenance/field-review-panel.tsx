"use client";

import { ConfirmationDialog, ErrorAlert, LoadingState, StatusBadge, SuccessBanner } from "@/components/shared";
import { getFieldReview, getFieldReviewPhoto, processFieldReview, type FieldReview } from "@/lib/api/maintenance";
import { useLocaleFormatters } from "@/i18n/format";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useTranslations } from "next-intl";
import Image from "next/image";
import { useEffect, useState } from "react";

type Props = { tenantId: string; workOrderId: string; canProcessMeter: boolean };
const reviewKey = (tenantId: string, workOrderId: string) => ["maintenance", tenantId, "field-review", workOrderId];

export function FieldReviewPanel(props: Props) {
  const t = useTranslations();
  const { tenantId, workOrderId } = props;
  const review = useQuery({
    queryKey: reviewKey(tenantId, workOrderId),
    queryFn: ({ signal }) => getFieldReview(tenantId, workOrderId, signal),
    retry: false,
  });
  if (review.isPending) return <LoadingState label={t("maintenance.checkingField")} />;
  if (review.error) {
    return <ErrorAlert message={t("maintenance.couldNotLoadField", { message: review.error.message })} onRetry={() => void review.refetch()} />;
  }
  if (!review.data) return null;
  if (review.data.workOrderId && review.data.workOrderId !== workOrderId) {
    return <ErrorAlert message={t("maintenance.fieldMismatch")} />;
  }
  return <Submission key={review.data.id} {...props} review={review.data} />;
}

function Submission({ tenantId, workOrderId, canProcessMeter, review }: Props & { review: FieldReview }) {
  const t = useTranslations();
  const { formatDateTime } = useLocaleFormatters();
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
    <section className="panel space-y-4" aria-label={t("maintenance.mobileFieldReview")}>
      <div className="flex flex-wrap items-center gap-3">
        <h2 className="font-semibold">{t("maintenance.mobileFieldReview")}</h2>
        <StatusBadge status={review.status} />
      </div>
      <dl className="grid gap-4 text-sm sm:grid-cols-2 lg:grid-cols-3">
        {Object.entries({
          [t("maintenance.issue")]: review.issueType?.replaceAll("_", " "),
          [t("inventory.submitted")]: formatDateTime(review.submittedAt),
          [t("maintenance.decided")]: review.decidedAt && formatDateTime(review.decidedAt), [t("maintenance.decisionReason")]: review.reason,
          [t("inventory.serialNumber")]: review.serialNumber, [t("maintenance.model")]: review.model, [t("maintenance.reading")]: review.reading,
          [t("maintenance.previousReading")]: review.oldReading, [t("maintenance.readingStatus")]: review.readingStatus?.replaceAll("_", " "),
          [t("maintenance.measured")]: review.measuredAt && formatDateTime(review.measuredAt), [t("maintenance.replacementReason")]: review.replacementReason,
          [t("maintenance.latitude")]: review.latitude, [t("maintenance.longitude")]: review.longitude, [t("common.notes")]: review.notes,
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
                {photo === index ? t("maintenance.hidePhoto", { n: index + 1 }) : t("maintenance.viewPhoto", { n: index + 1 })}
              </button>
            ))}
          </div>
          {photo != null && photo < photoCount && (
            <PhotoPreview key={photo} tenantId={tenantId} workOrderId={workOrderId} reviewId={id} index={photo} />
          )}
        </>
      )}
      <ErrorAlert message={process.error?.message} />
      <SuccessBanner message={process.isSuccess && review.status === "PROCESSED" ? t("maintenance.fieldProcessed") : null} />
      {id && canProcess && (
        <>
          <button className="control" disabled={process.isPending} onClick={() => setConfirm(true)}>
            {t("maintenance.processSubmission")}
          </button>
          <ConfirmationDialog open={confirm} title={t("maintenance.processApproved")}
            description={meter
              ? t("maintenance.applyMeterChange")
              : t("maintenance.applyFieldSubmission")}
            confirmLabel={t("maintenance.confirmProcessing")} busy={process.isPending}
            onCancel={() => setConfirm(false)} onConfirm={() => process.mutate(id)} />
        </>
      )}
    </section>
  );
}

function PhotoPreview({ tenantId, workOrderId, reviewId, index }: {
  tenantId: string; workOrderId: string; reviewId: string; index: number;
}) {
  const t = useTranslations();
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
    return <ErrorAlert message={photo.error?.message ?? t("maintenance.couldNotDisplayPhoto")} onRetry={() => void photo.refetch()} />;
  }
  return url ? (
    <Image unoptimized src={url} alt={t("maintenance.fieldEvidencePhoto", { n: index + 1 })} width={800} height={600}
      className="max-h-96 w-auto max-w-full object-contain" onError={() => setFailed(true)} />
  ) : <LoadingState label={t("maintenance.loadingPhoto")} />;
}
