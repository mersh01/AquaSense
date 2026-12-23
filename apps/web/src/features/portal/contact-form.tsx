"use client";

import { DynamicForm, ErrorAlert, SuccessBanner } from "@/components/shared";
import { updatePortalContact, type PortalCustomerSummary } from "@/lib/api/portal";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { z } from "zod";

const schema = z.object({
  phone: z.string().trim().max(30),
  email: z.string().trim().max(255).email().or(z.literal("")),
  address: z.string().trim().max(2000),
}).refine((value) => value.phone || value.email || value.address, {
  message: "Enter a phone, email or address.",
});

export function PortalContactForm({ tenantId, customer }: { tenantId: string; customer: PortalCustomerSummary }) {
  const client = useQueryClient();
  const save = useMutation({
    mutationFn: (input: z.infer<typeof schema>) => updatePortalContact(tenantId, {
      phone: input.phone || undefined, email: input.email || undefined, address: input.address || undefined,
    }),
    onSuccess: () => client.invalidateQueries({ queryKey: ["portal", tenantId, "account"] }),
  });
  return (
    <section className="space-y-3">
      <h3 className="font-medium">Update contact details</h3>
      <SuccessBanner message={save.isSuccess ? "Contact details saved." : null} />
      <ErrorAlert message={save.error?.message} />
      <DynamicForm schema={schema} busy={save.isPending} submitLabel="Save contact"
        defaultValues={{ phone: customer.phone ?? "", email: customer.email ?? "", address: customer.address ?? "" }}
        onSubmit={(values) => save.mutate(values)} fields={[
          { name: "phone", label: "Phone", type: "text" },
          { name: "email", label: "Email", type: "text" },
          { name: "address", label: "Address", type: "textarea", colSpan: 2 },
        ]} />
    </section>
  );
}