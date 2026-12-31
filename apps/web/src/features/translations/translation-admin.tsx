"use client";

import {
  ConfirmationDialog,
  DataTable,
  DetailDrawer,
  DynamicForm,
  EmptyState,
  ErrorAlert,
  LoadingState,
  StatisticsCard,
  StatusBadge,
  SuccessBanner,
  type DynamicFieldConfig,
} from "@/components/shared";
import {
  addLanguage,
  exportTranslations,
  importTranslations,
  listAdminLanguages,
  listAvailableLanguages,
  listTranslationEntries,
  publishTranslations,
  saveTranslationDraft,
  setLanguageEnabled,
  type AdminLanguage,
  type TranslationEntry,
} from "@/lib/api/translations";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import type { ColumnDef } from "@tanstack/react-table";
import { useMemo, useState } from "react";
import { z } from "zod";

const addSchema = z.object({
  code: z.string().min(2),
  name: z.string().optional(),
});
const editSchema = z.object({
  value: z.string().min(1, "Enter a translation"),
});

export function TranslationAdmin({ tenantId }: { tenantId: string }) {
  const client = useQueryClient();
  const [language, setLanguage] = useState("en");
  const [query, setQuery] = useState("");
  const [page, setPage] = useState(0);
  const [selected, setSelected] = useState<TranslationEntry | null>(null);
  const [adding, setAdding] = useState(false);
  const [disableTarget, setDisableTarget] = useState<AdminLanguage | null>(null);
  const [publishOpen, setPublishOpen] = useState(false);
  const [message, setMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const languages = useQuery({
    queryKey: ["translation-admin-languages", tenantId],
    queryFn: () => listAdminLanguages(tenantId),
  });
  const available = useQuery({
    queryKey: ["translation-available-languages", tenantId],
    queryFn: () => listAvailableLanguages(tenantId),
  });
  const entries = useQuery({
    queryKey: ["translation-admin-entries", tenantId, language, query, page],
    queryFn: () => listTranslationEntries(tenantId, language, query, page),
    enabled: Boolean(language),
  });

  const current = languages.data?.find((entry) => entry.code === language) ?? languages.data?.[0];

  const refresh = async () => {
    await Promise.all([
      client.invalidateQueries({ queryKey: ["translation-admin-languages", tenantId] }),
      client.invalidateQueries({ queryKey: ["translation-available-languages", tenantId] }),
      client.invalidateQueries({ queryKey: ["translation-admin-entries", tenantId] }),
    ]);
  };

  const save = useMutation({
    mutationFn: (value: string) => saveTranslationDraft(tenantId, language, selected!.key, value),
    onSuccess: async () => {
      setSelected(null);
      setMessage("Draft saved. Publish to make it live.");
      await refresh();
    },
    onError: (err: Error) => setError(err.message),
  });

  const columns = useMemo<ColumnDef<TranslationEntry, unknown>[]>(
    () => [
      { accessorKey: "key", header: "Key", cell: ({ row }) => <span className="font-mono text-xs">{row.original.key}</span> },
      { accessorKey: "english", header: "English", cell: ({ row }) => row.original.english },
      {
        accessorKey: "tenantValue",
        header: "Translation",
        cell: ({ row }) => row.original.tenantValue || row.original.platformValue || "—",
      },
      {
        accessorKey: "status",
        header: "Status",
        cell: ({ row }) => <StatusBadge status={row.original.status ?? "MISSING"} />,
      },
    ],
    [],
  );

  if (languages.isLoading) return <LoadingState label="Loading languages…" />;
  if (languages.isError) {
    return <ErrorAlert message="Unable to load languages." onRetry={() => void languages.refetch()} />;
  }

  async function download(format: "csv" | "json") {
    setError(null);
    try {
      const body = await exportTranslations(tenantId, language, format);
      const blob = new Blob([body], {
        type: format === "csv" ? "text/csv;charset=utf-8" : "application/json;charset=utf-8",
      });
      const url = URL.createObjectURL(blob);
      const link = document.createElement("a");
      link.href = url;
      link.download = `translations-${language}.${format}`;
      link.click();
      URL.revokeObjectURL(url);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Export failed");
    }
  }

  async function onImport(file: File | undefined) {
    if (!file) return;
    setError(null);
    try {
      const result = await importTranslations(tenantId, language, file);
      setMessage(`Imported ${result.importedCount} draft translations.`);
      await refresh();
    } catch (err) {
      setError(err instanceof Error ? err.message : "Import failed");
    }
  }

  return (
    <div className="space-y-5">
      {message ? <SuccessBanner message={message} /> : null}
      {error ? <ErrorAlert message={error} /> : null}

      <div className="grid gap-3 md:grid-cols-3">
        <StatisticsCard label="Language" value={current?.name ?? language} subtitle={current?.code} />
        <StatisticsCard
          label="Completion"
          value={`${current?.completionPercent ?? 0}%`}
          subtitle={`${current?.publishedKeys ?? 0} of ${current?.totalKeys ?? 0} keys published`}
        />
        <StatisticsCard
          label="Status"
          value={current?.enabled ? "Enabled" : "Disabled"}
          subtitle={current?.defaultLanguage ? "Default language" : "Optional language"}
        />
      </div>

      <div className="flex flex-wrap items-end gap-3">
        <label className="text-sm">
          Language
          <select
            className="control mt-1"
            aria-label="Translation language"
            value={language}
            onChange={(event) => {
              setLanguage(event.target.value);
              setPage(0);
            }}
          >
            {(languages.data ?? []).map((entry) => (
              <option key={entry.code} value={entry.code}>
                {entry.name} ({entry.completionPercent}%)
              </option>
            ))}
          </select>
        </label>
        <label className="text-sm">
          Search
          <input
            className="control mt-1"
            aria-label="Search translations"
            value={query}
            onChange={(event) => {
              setQuery(event.target.value);
              setPage(0);
            }}
          />
        </label>
        <button type="button" className="control" onClick={() => setAdding(true)}>
          Add language
        </button>
        {current && !current.defaultLanguage ? (
          <button
            type="button"
            className="control"
            onClick={() =>
              current.enabled
                ? setDisableTarget(current)
                : void setLanguageEnabled(tenantId, current.code, true).then(refresh)
            }
          >
            {current.enabled ? "Disable language" : "Enable language"}
          </button>
        ) : null}
        <button type="button" className="control" onClick={() => void download("csv")}>
          Export CSV
        </button>
        <button type="button" className="control" onClick={() => void download("json")}>
          Export JSON
        </button>
        <label className="control cursor-pointer">
          Import CSV or JSON
          <input
            className="sr-only"
            type="file"
            accept=".csv,.json,text/csv,application/json"
            aria-label="Import translations"
            onChange={(event) => void onImport(event.target.files?.[0])}
          />
        </label>
        <button type="button" className="control" onClick={() => setPublishOpen(true)}>
          Publish
        </button>
      </div>

      {entries.isLoading ? <LoadingState label="Loading translations…" /> : null}
      {entries.isError ? <ErrorAlert message="Unable to load translations." onRetry={() => void entries.refetch()} /> : null}
      {entries.data && entries.data.content.length === 0 ? (
        <EmptyState title="No matching translations" description="Try another search or language." />
      ) : null}
      {entries.data && entries.data.content.length > 0 ? (
        <DataTable
          data={entries.data.content}
          columns={columns}
          searchable={false}
          onRowClick={setSelected}
          serverPage={{
            index: entries.data.page,
            count: Math.max(1, Math.ceil(entries.data.totalElements / entries.data.size)),
            total: entries.data.totalElements,
            onChange: setPage,
          }}
        />
      ) : null}

      <DetailDrawer
        open={Boolean(selected)}
        title={selected?.key ?? "Translation"}
        subtitle="Plain text only. Keep the same placeholders as English."
        onClose={() => setSelected(null)}
      >
        {selected ? (
          <div className="space-y-4 p-5">
            <p className="text-sm text-slate-600">{selected.english}</p>
            {selected.placeholders.length > 0 ? (
              <p className="text-xs text-slate-500">Placeholders: {selected.placeholders.join(", ")}</p>
            ) : null}
            <DynamicForm
              schema={editSchema}
              defaultValues={{ value: selected.tenantValue ?? selected.platformValue ?? selected.english }}
              fields={[{ name: "value", label: "Translation", type: "textarea", rows: 4 }] satisfies DynamicFieldConfig<"value">[]}
              submitLabel="Save draft"
              busy={save.isPending}
              error={save.error instanceof Error ? save.error.message : null}
              onSubmit={async (values) => {
                setError(null);
                await save.mutateAsync(values.value);
              }}
            />
          </div>
        ) : null}
      </DetailDrawer>

      <DetailDrawer open={adding} title="Add language" onClose={() => setAdding(false)}>
        <div className="p-5">
          <DynamicForm
            schema={addSchema}
            fields={[
              {
                name: "code",
                label: "Language",
                type: "searchable-select",
                options: (available.data ?? []).map((entry) => ({ value: entry.code, label: `${entry.name} (${entry.code})` })),
              },
              { name: "name", label: "Display name", type: "text" },
            ]}
            submitLabel="Add language"
            onSubmit={async (values) => {
              setError(null);
              await addLanguage(tenantId, values.code, values.name);
              setAdding(false);
              setLanguage(values.code);
              setMessage("Language added.");
              await refresh();
            }}
          />
          {(available.data ?? []).length === 0 ? (
            <p className="mt-3 text-sm text-slate-500">All platform languages are already added.</p>
          ) : null}
        </div>
      </DetailDrawer>

      <ConfirmationDialog
        open={Boolean(disableTarget)}
        title="Disable language"
        description={`Disable ${disableTarget?.name ?? "this language"} for this utility? Published text stays stored.`}
        confirmLabel="Disable"
        destructive
        onCancel={() => setDisableTarget(null)}
        onConfirm={() => {
          if (!disableTarget) return;
          void setLanguageEnabled(tenantId, disableTarget.code, false).then(async () => {
            setDisableTarget(null);
            setMessage("Language disabled.");
            await refresh();
          });
        }}
      />
      <ConfirmationDialog
        open={publishOpen}
        title="Publish translations"
        description={`Publish draft ${current?.name ?? language} translations for this utility?`}
        confirmLabel="Publish"
        onCancel={() => setPublishOpen(false)}
        onConfirm={() => {
          void publishTranslations(tenantId, language).then(async (result) => {
            setPublishOpen(false);
            setMessage(`Published ${result.publishedCount} translations.`);
            await refresh();
          });
        }}
      />
    </div>
  );
}
