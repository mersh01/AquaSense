"use client";

import { SearchableSelect, type SelectOption } from "@/components/shared/searchable-select";
import { cn } from "@/lib/utils";
import { zodResolver } from "@hookform/resolvers/zod";
import { useTranslations } from "next-intl";
import { useId } from "react";
import { Controller, useForm, type DefaultValues, type FieldValues, type Path, type Resolver } from "react-hook-form";
import type { z } from "zod";

export type DynamicFieldType =
  | "text"
  | "number"
  | "textarea"
  | "select"
  | "searchable-select"
  | "checkbox"
  | "date"
  | "datetime";

export type DynamicFieldConfig<TName extends string = string> = {
  name: TName;
  label: string;
  type: DynamicFieldType;
  placeholder?: string;
  description?: string;
  options?: SelectOption[];
  onSearch?: (query: string) => void;
  loading?: boolean;
  error?: string | null;
  emptyMessage?: string;
  selectedOption?: SelectOption | null;
  step?: string;
  min?: number;
  max?: number;
  rows?: number;
  colSpan?: 1 | 2;
  disabled?: boolean;
};

export type DynamicFormProps<TValues extends FieldValues> = {
  schema: z.ZodType<TValues>;
  fields: DynamicFieldConfig<Extract<keyof TValues, string>>[];
  defaultValues?: DefaultValues<TValues>;
  onSubmit: (values: TValues) => Promise<void> | void;
  submitLabel?: string;
  busy?: boolean;
  error?: string | null;
  columns?: 1 | 2;
  className?: string;
};

export function DynamicForm<TValues extends FieldValues>({
  schema,
  fields,
  defaultValues,
  onSubmit,
  submitLabel,
  busy = false,
  error = null,
  columns = 2,
  className,
}: DynamicFormProps<TValues>) {
  const t = useTranslations();
  const formId = useId();
  const {
    register,
    control,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<TValues>({
    resolver: zodResolver(schema as Parameters<typeof zodResolver>[0]) as unknown as Resolver<TValues>,
    defaultValues,
  });

  const submitting = busy || isSubmitting;

  return (
    <form
      onSubmit={(e) => void handleSubmit(onSubmit)(e)}
      className={cn("space-y-4", className)}
    >
      <div
        className={cn(
          "grid gap-3",
          columns === 2 ? "sm:grid-cols-2" : "grid-cols-1",
        )}
      >
        {fields.map((field) => {
          const fieldError = errors[field.name]?.message as string | undefined;
          const id = `${formId}-${field.name}`;
          const inputProps = {
            id,
            "aria-invalid": Boolean(fieldError),
            "aria-describedby": fieldError ? `${id}-error` : field.description ? `${id}-help` : undefined,
          };
          const feedback = (
            <>
              {field.description && <p id={`${id}-help`} className="mt-1 text-xs text-slate-500">{field.description}</p>}
              {fieldError && <p id={`${id}-error`} role="alert" className="mt-1 text-xs text-rose-700">{fieldError}</p>}
            </>
          );
          const spanClass = field.colSpan === 2 && columns === 2 ? "sm:col-span-2" : "";
          const fieldPath = field.name as unknown as Path<TValues>;

          if (field.type === "checkbox") {
            return (
              <div key={field.name} className={cn("flex items-start gap-2 pt-1", spanClass)}>
                <input
                  {...inputProps}
                  type="checkbox"
                  disabled={field.disabled || submitting}
                  {...register(fieldPath)}
                  className="mt-0.5 h-4 w-4 rounded border-slate-300 text-sky-700 focus:ring-sky-500"
                />
                <div>
                  <label htmlFor={id} className="text-sm font-medium text-slate-800">
                    {field.label}
                  </label>
                  {feedback}
                </div>
              </div>
            );
          }

          return (
            <div key={field.name} className={cn("min-w-0", spanClass)}>
              <label htmlFor={id} className="block text-xs font-medium text-slate-700">
                {field.label}
              </label>
              {field.type === "textarea" ? (
                <textarea
                  {...inputProps}
                  rows={field.rows ?? 3}
                  disabled={field.disabled || submitting}
                  placeholder={field.placeholder}
                  {...register(fieldPath)}
                  className="mt-1 w-full rounded-md border border-slate-300 bg-white px-3 py-2 text-sm focus:border-sky-500 focus:outline-none focus:ring-1 focus:ring-sky-500 disabled:bg-slate-100"
                />
              ) : field.type === "select" ? (
                <select
                  {...inputProps}
                  disabled={field.disabled || submitting}
                  {...register(fieldPath)}
                  className="mt-1 w-full rounded-md border border-slate-300 bg-white px-3 py-2 text-sm focus:border-sky-500 focus:outline-none focus:ring-1 focus:ring-sky-500 disabled:bg-slate-100"
                >
                  <option value="">{field.placeholder ?? t("common.selectEmpty")}</option>
                  {(field.options ?? []).map((opt) => (
                    <option key={opt.value} value={opt.value} disabled={opt.disabled}>
                      {opt.label}
                    </option>
                  ))}
                </select>
              ) : field.type === "searchable-select" ? (
                <div className="mt-1">
                  <Controller
                    control={control}
                    name={fieldPath}
                    render={({ field: ctrl }) => (
                      <SearchableSelect
                        {...inputProps}
                        options={field.options ?? []}
                        value={(ctrl.value as string | null) ?? null}
                        onChange={(val) => ctrl.onChange(val ?? "")}
                        placeholder={field.placeholder}
                        disabled={field.disabled || submitting}
                        onSearch={field.onSearch}
                        loading={field.loading}
                        error={field.error}
                        emptyMessage={field.emptyMessage}
                        selectedOption={field.selectedOption}
                      />
                    )}
                  />
                </div>
              ) : (
                <input
                  {...inputProps}
                  type={field.type === "datetime" ? "datetime-local" : field.type}
                  step={field.step}
                  min={field.min}
                  max={field.max}
                  disabled={field.disabled || submitting}
                  placeholder={field.placeholder}
                  {...register(fieldPath, {
                    valueAsNumber: field.type === "number",
                  })}
                  className="mt-1 w-full rounded-md border border-slate-300 bg-white px-3 py-2 text-sm focus:border-sky-500 focus:outline-none focus:ring-1 focus:ring-sky-500 disabled:bg-slate-100"
                />
              )}
              {feedback}
            </div>
          );
        })}
      </div>

      {error ? (
        <p role="alert" className="rounded-md border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700">
          {error}
        </p>
      ) : null}

      <div className="flex justify-end">
        <button
          type="submit"
          disabled={submitting}
          className="rounded-md bg-sky-700 px-4 py-2 text-sm font-medium text-white shadow-sm hover:bg-sky-800 disabled:opacity-50"
        >
          {submitting ? t("common.saving") : (submitLabel ?? t("common.save"))}
        </button>
      </div>
    </form>
  );
}
