"use client";

import { DynamicForm, ErrorAlert, SuccessBanner } from "@/components/shared";
import {
  createCustomerAccount, linkCustomerUser, unlinkCustomerUser, updateCustomer, type Customer,
} from "@/lib/api/customers";
import { listTenantMembers } from "@/lib/api/roles";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { z } from "zod";

const profileSchema = z.object({
  fullName: z.string().trim().min(1, "Enter a full name").max(200),
  phone: z.string().trim().max(30),
  email: z.string().trim().max(255).email().or(z.literal("")),
  address: z.string().trim().max(2000),
  status: z.enum(["ACTIVE", "INACTIVE", "SUSPENDED"]),
});

const accountSchema = z.object({
  accountNumber: z.string().trim().min(1, "Enter an account number").max(100),
  accountType: z.enum(["WATER", "SEWER", "COMBINED"]),
});

const linkSchema = z.object({ userId: z.string().min(1, "Choose a tenant member") });

export function CustomerProfileForm({ tenantId, customer }: { tenantId: string; customer: Customer }) {
  const client = useQueryClient();
  const save = useMutation({
    mutationFn: (input: z.infer<typeof profileSchema>) => updateCustomer(tenantId, customer.id, {
      fullName: input.fullName,
      phone: input.phone || undefined,
      email: input.email || undefined,
      address: input.address || undefined,
      status: input.status,
    }),
    onSuccess: () => client.invalidateQueries({ queryKey: ["customer", tenantId, customer.id] }),
  });
  return (
    <section className="panel space-y-3">
      <h2 className="font-semibold">Update customer</h2>
      <SuccessBanner message={save.isSuccess ? "Customer record updated." : null} />
      <ErrorAlert message={save.error?.message} />
      <DynamicForm key={`${customer.id}-${customer.status}`} schema={profileSchema} busy={save.isPending}
        submitLabel="Save customer" defaultValues={{
          fullName: customer.fullName, phone: customer.phone ?? "", email: customer.email ?? "",
          address: customer.address ?? "", status: customer.status as "ACTIVE" | "INACTIVE" | "SUSPENDED",
        }}
        onSubmit={(values) => save.mutate(values)} fields={[
          { name: "fullName", label: "Full name", type: "text" },
          { name: "status", label: "Status", type: "select", options: [
            { value: "ACTIVE", label: "ACTIVE" }, { value: "INACTIVE", label: "INACTIVE" },
            { value: "SUSPENDED", label: "SUSPENDED" },
          ] },
          { name: "phone", label: "Phone", type: "text" },
          { name: "email", label: "Email", type: "text" },
          { name: "address", label: "Address", type: "textarea", colSpan: 2 },
        ]} />
    </section>
  );
}

export function OpenCustomerAccount({ tenantId, customerId }: { tenantId: string; customerId: string }) {
  const client = useQueryClient();
  const [revision, setRevision] = useState(0);
  const open = useMutation({
    mutationFn: (input: z.infer<typeof accountSchema>) => createCustomerAccount(tenantId, customerId, input),
    onSuccess: () => {
      setRevision((value) => value + 1);
      return client.invalidateQueries({ queryKey: ["accounts", tenantId, customerId] });
    },
  });
  return (
    <section className="panel space-y-3">
      <h2 className="font-semibold">Open additional account</h2>
      <SuccessBanner message={open.data && `Opened ${open.data.accountNumber}.`} />
      <ErrorAlert message={open.error?.message} />
      <DynamicForm key={revision} schema={accountSchema} defaultValues={{ accountType: "WATER" }}
        busy={open.isPending} submitLabel="Open account" onSubmit={(values) => open.mutate(values)}
        fields={[
          { name: "accountNumber", label: "Account number", type: "text" },
          { name: "accountType", label: "Account type", type: "select", options: [
            { value: "WATER", label: "WATER" }, { value: "SEWER", label: "SEWER" },
            { value: "COMBINED", label: "COMBINED" },
          ] },
        ]} />
    </section>
  );
}

export function CustomerPortalLink({ tenantId, customerId }: { tenantId: string; customerId: string }) {
  const client = useQueryClient();
  const members = useQuery({
    queryKey: ["tenant-members", tenantId],
    queryFn: () => listTenantMembers(tenantId),
  });
  const link = useMutation({
    mutationFn: (userId: string) => linkCustomerUser(tenantId, customerId, userId),
    onSuccess: () => client.invalidateQueries({ queryKey: ["customer", tenantId, customerId] }),
  });
  const unlink = useMutation({
    mutationFn: (userId: string) => unlinkCustomerUser(tenantId, customerId, userId),
  });
  return (
    <section className="panel space-y-3">
      <h2 className="font-semibold">Customer portal login</h2>
      <p className="text-sm text-slate-600">Link a tenant member so they can use the customer portal for this account.</p>
      <ErrorAlert message={members.error?.message} onRetry={() => void members.refetch()} />
      <ErrorAlert message={link.error?.message ?? unlink.error?.message} />
      <SuccessBanner message={link.isSuccess ? "Portal user linked." : unlink.isSuccess ? "Portal user unlinked." : null} />
      {members.data?.length ? (
        <DynamicForm schema={linkSchema} busy={link.isPending || unlink.isPending} submitLabel="Link portal user"
          onSubmit={(values) => link.mutate(values.userId)} fields={[
            { name: "userId", label: "Tenant member", type: "select", colSpan: 2, options: members.data.map((member) => ({
              value: member.id, label: member.fullName || member.email || member.id,
            })) },
          ]} />
      ) : null}
      {link.data && (
        <button className="control" disabled={unlink.isPending} onClick={() => unlink.mutate(link.data.userId)}>
          Unlink {link.data.userId}
        </button>
      )}
    </section>
  );
}