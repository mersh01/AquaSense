import { DetailDrawer, DynamicForm, ErrorAlert, SuccessBanner, type DynamicFormProps } from "@/components/shared";
import { createPortalSupportTicket, submitPortalServiceRequest, type PortalConnection } from "@/lib/api/portal";
import { useMutation } from "@tanstack/react-query";
import { useState } from "react";
import type { FieldValues } from "react-hook-form";
import { z } from "zod";

const issues = ["LEAK_REPORT", "METER_CHECK", "RECONNECTION", "OTHER"] as const;
const categories = ["SERVICE", "BILLING", "TECHNICAL", "OTHER"] as const;
const ticketPriorities = ["LOW", "NORMAL", "HIGH"] as const;
const requestPriorities = [...ticketPriorities, "URGENT"] as const;
const description = z.string().trim().min(1, "Describe the issue.");
const requestSchema = z.object({
  issueType: z.enum(issues),
  priority: z.enum(requestPriorities),
  description,
});
const ticketSchema = z.object({
  category: z.enum(categories),
  priority: z.enum(ticketPriorities),
  subject: z.string().trim().min(1, "Enter a subject.").max(200, "Use at most 200 characters."),
  description,
});

function options(values: readonly string[]) {
  return values.map((value) => ({ value, label: value[0] + value.slice(1).replaceAll("_", " ").toLowerCase() }));
}

type SubmissionProps = {
  tenantId: string;
  connection: PortalConnection;
  onCreated: () => void;
};

type EntryProps<T extends FieldValues> = Pick<DynamicFormProps<T>, "schema" | "fields" | "defaultValues"> & {
  title: string;
  connection: PortalConnection;
  submitLabel: string;
  success: string;
  submit: (values: T) => Promise<unknown>;
  onCreated: () => void;
};

function NewEntry<T extends FieldValues>({
  title, connection, submitLabel, success, submit, onCreated, ...form
}: EntryProps<T>) {
  const [open, setOpen] = useState(false);
  const mutation = useMutation({
    mutationFn: submit,
    retry: false,
    onSuccess: () => {
      setOpen(false);
      onCreated();
    },
  });
  return (
    <div className="flex flex-wrap items-center gap-2">
      <SuccessBanner message={mutation.isSuccess ? success : null} />
      <button type="button" className="control" onClick={() => { mutation.reset(); setOpen(true); }}>
        {title}
      </button>
      <DetailDrawer open={open} title={title} subtitle={`Connection ${connection.connectionNumber}`}
        onClose={() => { if (!mutation.isPending) setOpen(false); }}>
        <ErrorAlert className="mb-4" message={mutation.isError ? "Submission failed. Check the details and try again." : null} />
        <DynamicForm<T> {...form} submitLabel={submitLabel} busy={mutation.isPending}
          onSubmit={(values) => mutation.mutate(values)} />
      </DetailDrawer>
    </div>
  );
}

export function NewRequest({ tenantId, connection, onCreated }: SubmissionProps) {
  return (
    <NewEntry<z.infer<typeof requestSchema>>
      title="New service request"
      connection={connection}
      submitLabel="Submit request"
      success="Service request submitted."
      schema={requestSchema}
      fields={[
        { name: "issueType", label: "Issue type", type: "select", options: options(issues) },
        { name: "priority", label: "Priority", type: "select", options: options(requestPriorities) },
        { name: "description", label: "Description", type: "textarea", colSpan: 2 },
      ]}
      defaultValues={{ issueType: "LEAK_REPORT", priority: "NORMAL", description: "" }}
      submit={(values) => submitPortalServiceRequest(tenantId, { ...values, serviceConnectionId: connection.id })}
      onCreated={onCreated}
    />
  );
}

export function NewTicket({ tenantId, connection, onCreated }: SubmissionProps) {
  return (
    <NewEntry<z.infer<typeof ticketSchema>>
      title="New support ticket"
      connection={connection}
      submitLabel="Open ticket"
      success="Support ticket opened."
      schema={ticketSchema}
      fields={[
        { name: "category", label: "Category", type: "select", options: options(categories) },
        { name: "priority", label: "Priority", type: "select", options: options(ticketPriorities) },
        { name: "subject", label: "Subject", type: "text", colSpan: 2 },
        { name: "description", label: "Description", type: "textarea", colSpan: 2 },
      ]}
      defaultValues={{ category: "SERVICE", priority: "NORMAL", subject: "", description: "" }}
      submit={(values) => createPortalSupportTicket(tenantId, { ...values, serviceConnectionId: connection.id })}
      onCreated={onCreated}
    />
  );
}
