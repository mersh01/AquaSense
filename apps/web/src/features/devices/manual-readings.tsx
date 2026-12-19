"use client";

import { ApprovalDialog, DataTable, DynamicForm, ErrorAlert, FileUploader, StatusBadge, SuccessBanner } from "@/components/shared";
import { approveManualReading, listManualReadings, rejectManualReading, submitManualReading, type ManualMeterReadingSubmission } from "@/lib/api/telemetry";
import { formatDateTime } from "@/lib/utils";
import { useMutation, useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { z } from "zod";
import { readingSchema, readingUnits, useRefreshReadings } from "./reading-input";

const manualSchema = readingSchema.extend({ evidenceNotes: z.string().trim() });

export function ManualSubmission({ tenantId, deviceId }: { tenantId: string; deviceId: string }) {
  const refresh = useRefreshReadings(tenantId, deviceId);
  const [uri, setUri] = useState("");
  const [error, setError] = useState("");
  const [revision, setRevision] = useState(0);
  const [lastSubmission, setLastSubmission] = useState("");
  const submit = useMutation({
    mutationFn: (input: z.infer<typeof manualSchema>) => {
      if (!uri) throw new Error("Upload evidence before submitting.");
      return submitManualReading(tenantId, {
        ...input, deviceId, evidenceNotes: input.evidenceNotes || undefined,
        evidenceStorageUri: uri, measuredAt: new Date().toISOString(),
      });
    },
    onSuccess: (submission) => {
      setUri("");
      setLastSubmission(submission.id);
      setRevision((n) => n + 1);
      return refresh();
    },
  });
  return (
    <section className="panel space-y-3">
      <h2 className="font-semibold">Submit a manual reading</h2>
      <ErrorAlert message={error || submit.error?.message} />
      <SuccessBanner message={submit.data && `Reading submitted: ${submit.data.approvalStatus}.`} />
      <fieldset disabled={Boolean(uri) || submit.isPending}>
        <FileUploader key={revision} tenantId={tenantId} label="Upload evidence photo or PDF"
          onUploaded={(file) => { setUri(file.storageUri); setError(""); }} onError={setError} />
      </fieldset>
      {uri && <button type="button" disabled={submit.isPending} className="text-sm text-sky-800 hover:underline"
        onClick={() => { setUri(""); setRevision((n) => n + 1); }}>Replace evidence</button>}
      <DynamicForm key={lastSubmission} schema={manualSchema}
        submitLabel="Submit manual reading" defaultValues={{ readingUnit: "m3" }}
        onSubmit={(values) => {
          if (!uri) return setError("Upload evidence before submitting.");
          submit.mutate(values);
        }}
        busy={submit.isPending} fields={[
          { name: "readingValue", label: "Reading value", type: "number", min: 0, step: "0.001" },
          { name: "readingUnit", label: "Unit", type: "select", options: readingUnits },
          { name: "evidenceNotes", label: "Evidence notes", type: "text", colSpan: 2 },
        ]} />
    </section>
  );
}

type Decision = { reading: ManualMeterReadingSubmission; action: "approve" | "reject" };

export function ManualReadings({ tenantId, deviceId, canApprove }: {
  tenantId: string; deviceId: string; canApprove: boolean;
}) {
  const refresh = useRefreshReadings(tenantId, deviceId);
  const [page, setPage] = useState(0);
  const [pending, setPending] = useState<Decision | null>(null);
  const readings = useQuery({
    queryKey: ["telemetry", tenantId, deviceId, "manual", page],
    queryFn: () => listManualReadings(tenantId, deviceId, page),
  });
  const review = useMutation({
    mutationFn: ({ reading, action, reason }: Decision & { reason?: string }) => {
      if (action === "approve") return approveManualReading(tenantId, reading.id);
      if (!reason) throw new Error("A rejection reason is required.");
      return rejectManualReading(tenantId, reading.id, reason);
    },
    onSuccess: () => { setPending(null); return refresh(); },
  });
  return (
    <section className="space-y-3">
      <h2 className="font-semibold">Manual readings</h2>
      <ErrorAlert message={readings.error?.message} onRetry={() => void readings.refetch()} />
      <SuccessBanner message={review.data && `Reading ${review.data.approvalStatus.toLowerCase()}.`} />
      {!readings.isError && <DataTable<ManualMeterReadingSubmission> data={readings.data?.content ?? []}
        loading={readings.isLoading} searchable={false} emptyMessage="No manual readings submitted yet."
        serverPage={{ index: page, count: readings.data?.totalPages ?? 0, total: readings.data?.totalElements ?? 0, onChange: setPage }}
        columns={[
          { accessorKey: "submittedAt", header: "Submitted", cell: ({ row }) => formatDateTime(row.original.submittedAt) },
          { accessorKey: "readingValue", header: "Reading", cell: ({ row }) => `${row.original.readingValue ?? "—"} ${row.original.readingUnit ?? ""}` },
          { accessorKey: "approvalStatus", header: "Approval", cell: ({ row }) => <StatusBadge status={row.original.approvalStatus} /> },
          { accessorKey: "evidenceStorageUri", header: "Evidence" },
          { id: "actions", header: "Actions", cell: ({ row: { original: reading } }) => canApprove && reading.approvalStatus === "PENDING" ? (
            <div className="flex gap-3">
              <button className="text-emerald-800 hover:underline" disabled={review.isPending}
                onClick={() => { review.reset(); setPending({ reading, action: "approve" }); }}>Approve</button>
              <button className="text-rose-800 hover:underline" disabled={review.isPending}
                onClick={() => { review.reset(); setPending({ reading, action: "reject" }); }}>Reject</button>
            </div>
          ) : "—" },
        ]} />}
      {canApprove && pending && <ApprovalDialog open actionType={pending.action} title="Review manual reading"
        description={`Submitted ${formatDateTime(pending.reading.submittedAt)}: ${pending.reading.readingValue ?? "—"} ${pending.reading.readingUnit ?? ""}`}
        busy={review.isPending} error={review.error?.message} onCancel={() => setPending(null)}
        onConfirm={(reason) => review.mutate({ ...pending, reason })} />}
    </section>
  );
}
