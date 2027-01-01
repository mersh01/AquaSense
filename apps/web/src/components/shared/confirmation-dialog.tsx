"use client";

import { useTranslations } from "next-intl";
import { useEffect, useId, useRef, useState } from "react";

export type ConfirmationDialogProps = {
  open: boolean;
  title: string;
  description: string;
  confirmLabel?: string;
  cancelLabel?: string;
  destructive?: boolean;
  requireReason?: boolean;
  reasonLabel?: string;
  reasonPlaceholder?: string;
  busy?: boolean;
  error?: string;
  onCancel: () => void;
  onConfirm: (reason?: string) => void;
};

export function ConfirmationDialog({
  open,
  title,
  description,
  confirmLabel,
  cancelLabel,
  destructive = false,
  requireReason = false,
  reasonLabel,
  reasonPlaceholder,
  busy = false,
  error,
  onCancel,
  onConfirm,
}: ConfirmationDialogProps) {
  const t = useTranslations();
  const [reason, setReason] = useState("");
  const dialog = useRef<HTMLDialogElement>(null);
  const reasonId = useId();

  useEffect(() => {
    if (open) dialog.current?.showModal?.();
    else setReason("");
  }, [open]);

  if (!open) return null;

  const canConfirm = !busy && (!requireReason || reason.trim().length > 0);

  return (
    <dialog ref={dialog} aria-label={title} onCancel={(event) => {
      event.preventDefault();
      if (!busy) onCancel();
    }} className="w-[min(28rem,92vw)] rounded-xl border border-slate-200 bg-white p-5 shadow-xl">
        <h3 className="text-base font-semibold text-slate-900">{title}</h3>
        <p className="mt-1.5 text-sm text-slate-600">{description}</p>
        {error && <p role="alert" className="mt-2 text-sm text-rose-800">{error}</p>}
        {requireReason ? (
          <div className="mt-3">
            <label htmlFor={reasonId} className="block text-xs font-medium text-slate-700">{reasonLabel ?? t("common.reasonNotes")}</label>
            <textarea
              id={reasonId}
              rows={3}
              value={reason}
              onChange={(e) => setReason(e.target.value)}
              placeholder={reasonPlaceholder ?? t("common.enterReason")}
              className="mt-1 w-full rounded-md border border-slate-300 px-3 py-2 text-sm focus:border-sky-500 focus:outline-none focus:ring-1 focus:ring-sky-500"
            />
          </div>
        ) : null}
        <div className="mt-5 flex justify-end gap-2">
          <button
            type="button"
            disabled={busy}
            onClick={onCancel}
            className="rounded-md border border-slate-300 bg-white px-3 py-1.5 text-sm font-medium text-slate-700 hover:bg-slate-50"
          >
            {cancelLabel ?? t("common.cancel")}
          </button>
          <button
            type="button"
            disabled={!canConfirm}
            onClick={() => onConfirm(requireReason ? reason.trim() : undefined)}
            className={
              destructive
                ? "rounded-md bg-rose-600 px-3 py-1.5 text-sm font-medium text-white hover:bg-rose-700 disabled:opacity-50"
                : "rounded-md bg-sky-700 px-3 py-1.5 text-sm font-medium text-white hover:bg-sky-800 disabled:opacity-50"
            }
          >
            {busy ? t("common.processing") : (confirmLabel ?? t("common.confirm"))}
          </button>
        </div>
    </dialog>
  );
}

export function ApprovalDialog(
  props: Omit<ConfirmationDialogProps, "confirmLabel" | "reasonLabel"> & {
    actionType?: "approve" | "reject";
  },
) {
  const t = useTranslations();
  const isReject = props.actionType === "reject";
  return (
    <ConfirmationDialog
      {...props}
      destructive={isReject}
      requireReason={isReject || props.requireReason}
      confirmLabel={isReject ? t("common.reject") : t("common.approve")}
      reasonLabel={isReject ? t("common.rejectionReason") : t("common.approvalNotes")}
    />
  );
}
