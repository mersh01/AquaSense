"use client";

import { cn } from "@/lib/utils";
import {
  flexRender,
  getCoreRowModel,
  getFilteredRowModel,
  getPaginationRowModel,
  getSortedRowModel,
  useReactTable,
  type ColumnDef,
  type SortingState,
} from "@tanstack/react-table";
import { ArrowDown, ArrowUp, ArrowUpDown, ChevronLeft, ChevronRight, Search } from "lucide-react";
import { useTranslations } from "next-intl";
import { useState } from "react";

export type DataTableProps<TData> = {
  data: TData[];
  columns: ColumnDef<TData, unknown>[];
  searchPlaceholder?: string;
  searchable?: boolean;
  pageSize?: number;
  serverPage?: { index: number; count: number; total: number; onChange: (index: number) => void };
  loading?: boolean;
  emptyMessage?: string;
  onRowClick?: (row: TData) => void;
  toolbarExtra?: React.ReactNode;
  className?: string;
};

export function DataTable<TData>({
  data,
  columns,
  searchPlaceholder,
  searchable,
  pageSize = 10,
  serverPage,
  loading = false,
  emptyMessage,
  onRowClick,
  toolbarExtra,
  className,
}: DataTableProps<TData>) {
  const t = useTranslations();
  const [sorting, setSorting] = useState<SortingState>([]);
  const [globalFilter, setGlobalFilter] = useState("");

  const showSearch = searchable ?? (!serverPage || Boolean(searchPlaceholder));
  const filterLabel = searchPlaceholder ?? (serverPage ? t("common.filterPage") : t("common.filterRows"));
  const emptyText = emptyMessage ?? t("common.noRecords");
  const table = useReactTable({
    data,
    columns,
    state: {
      sorting, globalFilter: showSearch ? globalFilter : "",
      ...(serverPage && { pagination: { pageIndex: serverPage.index, pageSize } }),
    },
    manualPagination: Boolean(serverPage),
    pageCount: serverPage?.count,
    // Do not present sorting of one server page as a sort of the entire result.
    enableSorting: !serverPage,
    onSortingChange: setSorting,
    onGlobalFilterChange: setGlobalFilter,
    getCoreRowModel: getCoreRowModel(),
    getSortedRowModel: getSortedRowModel(),
    getFilteredRowModel: getFilteredRowModel(),
    getPaginationRowModel: getPaginationRowModel(),
    initialState: {
      pagination: { pageSize },
    },
  });

  return (
    <div className={cn("min-w-0 space-y-3", className)}>
      {(showSearch || toolbarExtra) && (
        <div className="flex flex-wrap items-center justify-between gap-2">
          {showSearch ? (
            <div className="relative min-w-[min(100%,220px)] flex-1 max-w-sm">
              <Search className="pointer-events-none absolute left-2.5 top-2.5 h-4 w-4 text-slate-400" />
              <input
                type="search"
                aria-label={filterLabel}
                value={globalFilter}
                onChange={(e) => setGlobalFilter(e.target.value)}
                placeholder={filterLabel}
                className="w-full rounded-md border border-slate-300 bg-white py-1.5 pl-8 pr-3 text-sm text-slate-900 placeholder:text-slate-400 focus:border-sky-500 focus:outline-none focus:ring-1 focus:ring-sky-500"
              />
            </div>
          ) : (
            <div />
          )}
          {toolbarExtra ? <div className="flex flex-wrap items-center gap-2">{toolbarExtra}</div> : null}
        </div>
      )}

      <div className="overflow-x-auto rounded-lg border border-slate-200 bg-white shadow-sm">
        <table className="w-full border-collapse text-sm" aria-busy={loading}>
          <thead className="bg-slate-50 text-left text-xs font-medium uppercase tracking-wide text-slate-500">
            {table.getHeaderGroups().map((headerGroup) => (
              <tr key={headerGroup.id} className="border-b border-slate-200">
                {headerGroup.headers.map((header) => {
                  const canSort = header.column.getCanSort();
                  const sort = header.column.getIsSorted();
                  const SortIcon = sort === "asc" ? ArrowUp : sort === "desc" ? ArrowDown : ArrowUpDown;
                  return (
                    <th key={header.id} scope="col" aria-sort={sort ? (sort === "asc" ? "ascending" : "descending") : undefined} className="px-3 py-2.5">
                      {header.isPlaceholder ? null : canSort ? (
                        <button
                          type="button"
                          onClick={header.column.getToggleSortingHandler()}
                          className="inline-flex items-center gap-1 hover:text-slate-800"
                        >
                          {flexRender(header.column.columnDef.header, header.getContext())}
                          <SortIcon aria-hidden className="h-3 w-3 text-slate-400" />
                        </button>
                      ) : (
                        flexRender(header.column.columnDef.header, header.getContext())
                      )}
                    </th>
                  );
                })}
              </tr>
            ))}
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading ? (
              <tr>
                <td colSpan={columns.length} className="px-3 py-8 text-center text-slate-500">
                  {t("common.loadingRecords")}
                </td>
              </tr>
            ) : table.getRowModel().rows.length === 0 ? (
              <tr>
                <td colSpan={columns.length} className="px-3 py-8 text-center text-slate-500">
                  {emptyText}
                </td>
              </tr>
            ) : (
              table.getRowModel().rows.map((row) => (
                <tr
                  key={row.id}
                  tabIndex={onRowClick ? 0 : undefined}
                  onKeyDown={onRowClick ? (event) => {
                    if (event.target === event.currentTarget && (event.key === "Enter" || event.key === " ")) {
                      event.preventDefault();
                      onRowClick(row.original);
                    }
                  } : undefined}
                  onClick={onRowClick ? (event) => {
                    if (!(event.target as Element).closest("a,button,input,label,select,textarea,[role=button]")) {
                      onRowClick(row.original);
                    }
                  } : undefined}
                  className={cn(
                    "transition-colors",
                    onRowClick ? "cursor-pointer hover:bg-sky-50/50" : "hover:bg-slate-50/70",
                  )}
                >
                  {row.getVisibleCells().map((cell) => (
                    <td key={cell.id} className="px-3 py-2.5 text-slate-700">
                      {flexRender(cell.column.columnDef.cell, cell.getContext())}
                    </td>
                  ))}
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>

      {table.getPageCount() > 1 || serverPage?.index ? (
        <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-slate-600">
          <span>
            {t("common.pageOf", {
              page: table.getState().pagination.pageIndex + 1,
              pages: table.getPageCount(),
              rows: serverPage?.total ?? table.getFilteredRowModel().rows.length,
            })}
          </span>
          <div className="flex items-center gap-1">
            <button
              type="button"
              disabled={loading || !table.getCanPreviousPage()}
              onClick={() => serverPage ? serverPage.onChange(serverPage.index - 1) : table.previousPage()}
              className="inline-flex items-center gap-1 rounded border border-slate-300 bg-white px-2 py-1 hover:bg-slate-50 disabled:opacity-40"
            >
              <ChevronLeft className="h-3.5 w-3.5" />
              {t("common.prev")}
            </button>
            <button
              type="button"
              disabled={loading || !table.getCanNextPage()}
              onClick={() => serverPage ? serverPage.onChange(serverPage.index + 1) : table.nextPage()}
              className="inline-flex items-center gap-1 rounded border border-slate-300 bg-white px-2 py-1 hover:bg-slate-50 disabled:opacity-40"
            >
              {t("common.next")}
              <ChevronRight className="h-3.5 w-3.5" />
            </button>
          </div>
        </div>
      ) : null}
    </div>
  );
}
