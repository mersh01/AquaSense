"use client";

import { ErrorAlert, LoadingState, SuccessBanner } from "@/components/shared";
import { tenantFetch } from "@/lib/api/http";
import { useLocaleFormatters } from "@/i18n/format";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useTranslations } from "next-intl";
import { FormEvent, useEffect, useState } from "react";

type TicketMessage = {
  id: string;
  authorType: string;
  body: string;
  hasPhoto: boolean;
  createdAt: string;
};

type MessagePage = {
  content: TicketMessage[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

type Translate = (key: string, values?: Record<string, string | number>) => string;

async function listMessages(tenantId: string, ticketId: string, page: number, t: Translate): Promise<MessagePage> {
  const response = await tenantFetch(
    tenantId,
    `support/tickets/${ticketId}/messages?page=${page}&size=20`,
  );
  if (!response.ok) {
    throw new Error(t("support.failedLoadConversation", { status: response.status }));
  }
  return response.json() as Promise<MessagePage>;
}

async function sendReply(
  tenantId: string,
  ticketId: string,
  operationId: string,
  body: string,
  photo: File | null,
  t: Translate,
): Promise<TicketMessage> {
  const form = new FormData();
  form.set("operationId", operationId);
  form.set("body", body);
  if (photo) form.set("photo", photo);
  const response = await tenantFetch(tenantId, `support/tickets/${ticketId}/messages`, {
    method: "POST",
    body: form,
  });
  if (!response.ok) {
    throw new Error(t("support.failedSendReply", { status: response.status }));
  }
  return response.json() as Promise<TicketMessage>;
}

function MessagePhoto({ tenantId, ticketId, messageId }: {
  tenantId: string; ticketId: string; messageId: string;
}) {
  const t = useTranslations();
  const [url, setUrl] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  useEffect(() => {
    let objectUrl: string | null = null;
    let cancelled = false;
    tenantFetch(tenantId, `support/tickets/${ticketId}/messages/${messageId}/photo`)
      .then(async (response) => {
        if (!response.ok) throw new Error(t("support.photoUnavailableStatus", { status: response.status }));
        const blob = await response.blob();
        objectUrl = URL.createObjectURL(blob);
        if (!cancelled) setUrl(objectUrl);
      })
      .catch((err: unknown) => {
        if (!cancelled) setError(err instanceof Error ? err.message : t("support.photoUnavailable"));
      });
    return () => {
      cancelled = true;
      if (objectUrl) URL.revokeObjectURL(objectUrl);
    };
  }, [tenantId, ticketId, messageId, t]);
  if (error) return <p className="text-sm text-slate-600">{error}</p>;
  if (!url) return <LoadingState label={t("support.loadingPhoto")} />;
  return <img src={url} alt={t("support.ticketAttachment")} className="max-h-64 rounded border" />;
}

export function TicketConversation({ tenantId, ticketId, status, manage }: {
  tenantId: string; ticketId: string; status: string; manage: boolean;
}) {
  const t = useTranslations();
  const { formatDateTime } = useLocaleFormatters();
  const client = useQueryClient();
  const [page, setPage] = useState(0);
  const [body, setBody] = useState("");
  const [photo, setPhoto] = useState<File | null>(null);
  const [operationId, setOperationId] = useState(() => crypto.randomUUID());
  const writable = status === "OPEN" || status === "IN_PROGRESS";
  const queryKey = ["support", tenantId, ticketId, "messages", page];
  const messages = useQuery({
    queryKey,
    queryFn: () => listMessages(tenantId, ticketId, page, t),
  });
  const reply = useMutation({
    mutationFn: () => sendReply(tenantId, ticketId, operationId, body.trim(), photo, t),
    onSuccess: () => {
      setBody("");
      setPhoto(null);
      setOperationId(crypto.randomUUID());
      setPage(0);
      return client.invalidateQueries({ queryKey: ["support", tenantId, ticketId, "messages"] });
    },
  });

  function onSubmit(event: FormEvent) {
    event.preventDefault();
    if (!body.trim() || reply.isPending) return;
    reply.mutate();
  }

  return (
    <section className="panel space-y-4">
      <h2 className="font-semibold">{t("support.conversation")}</h2>
      {messages.error ? (
        <ErrorAlert message={messages.error.message} onRetry={() => void messages.refetch()} />
      ) : messages.isPending ? (
        <LoadingState label={t("support.loadingConversation")} />
      ) : messages.data.content.length === 0 ? (
        <p className="text-sm text-slate-600">{t("support.noPublicMessages")}</p>
      ) : (
        <ul className="space-y-3">
          {messages.data.content.map((row) => (
            <li key={row.id} className="rounded border p-3 text-sm">
              <p className="font-medium">{row.authorType === "STAFF" ? t("support.staff") : t("support.customer")}</p>
              <p className="whitespace-pre-wrap">{row.body}</p>
              <p className="text-slate-600">{formatDateTime(row.createdAt)}</p>
              {row.hasPhoto && <MessagePhoto tenantId={tenantId} ticketId={ticketId} messageId={row.id} />}
            </li>
          ))}
        </ul>
      )}
      {messages.data && messages.data.totalPages > 1 && (
        <div className="flex gap-2">
          <button className="control" disabled={page === 0} onClick={() => setPage(page - 1)}>{t("support.newer")}</button>
          <button className="control" disabled={page + 1 >= messages.data.totalPages} onClick={() => setPage(page + 1)}>
            {t("support.older")}
          </button>
        </div>
      )}
      {!writable && <p className="text-sm text-slate-600">{t("support.ticketClosedReplies")}</p>}
      {manage && writable && (
        <form className="space-y-3" onSubmit={onSubmit}>
          <SuccessBanner message={reply.isSuccess ? t("support.replySent") : null} />
          <ErrorAlert message={reply.error?.message} />
          <label className="block text-sm">
            {t("support.publicReply")}
            <textarea
              className="control mt-1 w-full"
              maxLength={2000}
              rows={4}
              value={body}
              onChange={(event) => {
                setBody(event.target.value);
                setOperationId(crypto.randomUUID());
              }}
            />
          </label>
          <label className="block text-sm">
            {t("support.photoOptional")}
            <input
              className="mt-1 block"
              type="file"
              accept="image/jpeg,image/png,image/webp"
              onChange={(event) => {
                setPhoto(event.target.files?.[0] ?? null);
                setOperationId(crypto.randomUUID());
              }}
            />
          </label>
          <button className="control" type="submit" disabled={reply.isPending || !body.trim()}>
            {reply.isPending ? t("support.sending") : t("support.sendReply")}
          </button>
        </form>
      )}
    </section>
  );
}
