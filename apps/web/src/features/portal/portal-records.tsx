import { DataTable, DetailDrawer, ErrorAlert, LoadingState } from "@/components/shared";
import type { PortalPage } from "@/lib/api/portal";
import { skipToken, useQuery, useQueryClient } from "@tanstack/react-query";
import type { ColumnDef } from "@tanstack/react-table";
import { useState, type ReactNode } from "react";

type RecordsProps<Row, Detail> = {
  tenantId: string;
  resource: "invoices" | "requests" | "tickets";
  title: string;
  emptyMessage: string;
  readable?: boolean;
  create?: (onCreated: () => void) => ReactNode;
  list: (tenantId: string, page: number) => Promise<PortalPage<Row>>;
  columns: ColumnDef<Row>[];
  get: (tenantId: string, id: string) => Promise<Detail>;
  detailTitle: (row: Row) => string;
  renderDetail: (detail: Detail) => ReactNode;
};

export function PortalRecords<Row extends { id: string }, Detail>({
  tenantId, resource, title, emptyMessage, readable = true, create, list, columns, get, detailTitle, renderDetail,
}: RecordsProps<Row, Detail>) {
  const client = useQueryClient();
  const [page, setPage] = useState(0);
  const [selected, setSelected] = useState<Row | null>(null);
  const listKey = ["portal", tenantId, resource, "list"];
  const records = useQuery({
    queryKey: [...listKey, page],
    queryFn: () => list(tenantId, page),
    enabled: readable,
    retry: false,
    gcTime: 0,
  });
  const detail = useQuery({
    queryKey: ["portal", tenantId, resource, "detail", selected?.id],
    queryFn: readable && selected ? () => get(tenantId, selected.id) : skipToken,
    retry: false,
    gcTime: 0,
  });

  function onCreated() {
    setPage(0);
    void client.invalidateQueries({ queryKey: listKey, refetchType: page === 0 ? "active" : "none" });
  }

  return (
    <section className="panel space-y-4" aria-label={title}>
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="text-lg font-semibold">{title}</h2>
        {create?.(onCreated)}
      </div>
      {readable && (records.isError ? (
        <ErrorAlert message={`Unable to load ${title.toLowerCase()}.`} onRetry={() => void records.refetch()} />
      ) : !records.data ? (
        <LoadingState label={`Loading ${title.toLowerCase()}…`} />
      ) : (
        <DataTable
          data={records.data.content}
          searchable={false}
          emptyMessage={emptyMessage}
          pageSize={records.data.size}
          serverPage={{
            index: records.data.page,
            count: records.data.totalPages,
            total: records.data.totalElements,
            onChange: setPage,
          }}
          columns={[...columns, {
            id: "details",
            header: "Details",
            cell: ({ row }) => (
              <button type="button" className="control" aria-label={`View ${detailTitle(row.original)}`}
                onClick={() => setSelected(row.original)}>
                View
              </button>
            ),
          }]}
        />
      ))}
      {readable && selected && (
        <DetailDrawer open title={`Details: ${detailTitle(selected)}`} onClose={() => setSelected(null)}>
          {detail.isError ? (
            <ErrorAlert message="Unable to load details." onRetry={() => void detail.refetch()} />
          ) : detail.isSuccess ? renderDetail(detail.data) : <LoadingState label="Loading details…" />}
        </DetailDrawer>
      )}
    </section>
  );
}
