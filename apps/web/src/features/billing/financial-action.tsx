"use client";

import { ApprovalDialog, ConfirmationDialog, SuccessBanner } from "@/components/shared";
import type { FinancialPage } from "@/lib/api/financial";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";

type Action = {
  title: string;
  description: string;
  decision?: "approve" | "reject";
  requireReason?: boolean;
  destructive?: boolean;
  execute: (reason: string) => Promise<string>;
};

// Keep the validated payload (including its idempotency key) stable for retries.
export function useFinancialAction(tenantId: string) {
  const client = useQueryClient();
  const [action, setAction] = useState<Action | null>(null);
  const [revision, setRevision] = useState(0);
  const mutation = useMutation({
    retry: false,
    mutationFn: async ({ request, reason }: { request: Action; reason: string }) => {
      if (reason.length > 500) throw new Error("Reason must be 500 characters or fewer.");
      return request.execute(reason);
    },
    onSuccess: async () => {
      // A payment can change invoice balances, aging, collections and the ledger together.
      await client.invalidateQueries({ queryKey: ["finance", tenantId] });
      setRevision((value) => value + 1);
      setAction(null);
    },
  });
  const props = {
    open: Boolean(action),
    title: action?.title ?? "",
    description: action?.description ?? "",
    busy: mutation.isPending,
    error: mutation.error?.message,
    onCancel: () => setAction(null),
    onConfirm: (reason = "") => {
      if (action && !mutation.isPending) mutation.mutate({ request: action, reason });
    },
  };
  return {
    revision,
    busy: mutation.isPending,
    confirm(request: Action) {
      mutation.reset();
      setAction(request);
    },
    feedback: <>
      <SuccessBanner message={mutation.data} />
      {action?.decision ? <ApprovalDialog {...props} actionType={action.decision} /> :
        <ConfirmationDialog {...props} destructive={action?.destructive} requireReason={action?.requireReason} />}
    </>,
  };
}

export function serverPage<T>(page: FinancialPage<T> | undefined, onChange: (index: number) => void) {
  return page && { index: page.page, count: page.totalPages, total: page.totalElements, onChange };
}
