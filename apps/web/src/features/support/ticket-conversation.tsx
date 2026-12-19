"use client";

import { ErrorAlert, LoadingState, SuccessBanner } from "@/components/shared";
import { tenantFetch } from "@/lib/api/http";
import { formatDateTime } from "@/lib/utils";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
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

async function listMessages(tenantId: string, ticketId: string, page: number): Promise<MessagePage> {
  const response = await tenantFetch(
    tenantId,
    `support/tickets/${ticketId}/messages?page=${page}&size=20`,
  );
  if (!response.ok) {
    throw new Error(`Failed to load ticket conversation (${response.status})`);
  }
  return response.json() as Promise<MessagePage>;
}

async function sendReply(
  tenantId: string,
  ticketId: string,
  operationId: string,
  body: string,
  photo: File | null,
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
    throw new Error(`Failed to send ticket reply (${response.status})`);
  }
  return response.json() as Promise<TicketMessage>;
}

function MessagePhoto({ tenantId, ticketId, messageId }: {
  tenantId: string; ticketId: string; messageId: string;
}) {
  const [url, setUrl] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  useEffect(() => {
    let objectUrl: string | null = null;
    let cancelled = false;
    tenantFetch(tenantId, `support/tickets/${ticketId}/messages/${messageId}/photo`)
      .then(async (response) => {
        if (!response.ok) throw new Error(`Photo unavailable (${response.status})`);
        const blob = await response.blob();
        objectUrl = URL.createObjectURL(blob);
        if (!cancelled) setUrl(objectUrl);
      })
      .catch((err: unknown) => {
        if (!cancelled) setError(err instanceof Error ? err.message : "Photo unavailable");
      });
    return () => {
      cancelled = true;
      if (objectUrl) URL.revokeObjectURL(objectUrl);
    };
  }, [tenantId, ticketId, messageId]);
  if (error) return <p className="text-sm text-slate-600">{error}</p>;
  if (!url) return <LoadingState label="Loading photo…" />;
  return <img src={url} alt="Ticket attachment" className="max-h-64 rounded border" />;
}

export function TicketConversation({ tenantId, ticketId, status, manage }: {
  tenantId: string; ticketId: string; status: string; manage: boolean;
}) {
  const client = useQueryClient();
  const [page, setPage] = useState(0);
  const [body, setBody] = useState("");
  const [photo, setPhoto] = useState<File | null>(null);
  const [operationId, setOperationId] = useState(() => crypto.randomUUID());
  const writable = status === "OPEN" || status === "IN_PROGRESS";
  const queryKey = ["support", tenantId, ticketId, "messages", page];
  const messages = useQuery({
    queryKey,
    queryFn: () => listMessages(tenantId, ticketId, page),
  });
  const reply = useMutation({
    mutationFn: () => sendReply(tenantId, ticketId, operationId, body.trim(), photo),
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
      <h2 className="font-semibold">Conversation</h2>
      <p className="text-sm text-slate-600">Public replies only. Status notes stay in the history below.</p>
      {messages.error ? (
        <ErrorAlert message={messages.error.message} onRetry={() => void messages.refetch()} />
      ) : messages.isPending ? (
        <LoadingState label="Loading conversation…" />
      ) : messages.data.content.length === 0 ? (
        <p className="text-sm text-slate-600">No public messages yet.</p>
      ) : (
        <ul className="space-y-3">
          {messages.data.content.map((row) => (
            <li key={row.id} className="rounded border p-3 text-sm">
              <p className="font-medium">{row.authorType === "STAFF" ? "Staff" : "Customer"}</p>
              <p className="whitespace-pre-wrap">{row.body}</p>
              <p className="text-slate-600">{formatDateTime(row.createdAt)}</p>
              {row.hasPhoto && <MessagePhoto tenantId={tenantId} ticketId={ticketId} messageId={row.id} />}
            </li>
          ))}
        </ul>
      )}
      {messages.data && messages.data.totalPages > 1 && (
        <div className="flex gap-2">
          <button className="control" disabled={page === 0} onClick={() => setPage(page - 1)}>Newer</button>
          <button className="control" disabled={page + 1 >= messages.data.totalPages} onClick={() => setPage(page + 1)}>
            Older
          </button>
        </div>
      )}
      {!writable && <p className="text-sm text-slate-600">This ticket is no longer open for replies.</p>}
      {manage && writable && (
        <form className="space-y-3" onSubmit={onSubmit}>
          <SuccessBanner message={reply.isSuccess ? "Reply sent." : null} />
          <ErrorAlert message={reply.error?.message} />
          <label className="block text-sm">
            Public reply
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
            Photo (optional)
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
            {reply.isPending ? "Sending…" : "Send reply"}
          </button>
        </form>
      )}
    </section>
  );
}
