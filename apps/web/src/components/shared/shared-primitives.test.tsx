import {
  ApprovalDialog,
  DataTable,
  DynamicForm,
  ErrorAlert,
  PageHeader,
  StatusBadge,
  SuccessBanner,
  TenantRequiredState,
} from "@/components/shared";
import type { ColumnDef } from "@tanstack/react-table";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";
import { z } from "zod";

describe("Shared feedback and header primitives", () => {
  it("renders PageHeader with title, description, and actions", () => {
    render(
      <PageHeader
        title="Customers"
        description="Manage utility customers."
        actions={<button type="button">New Customer</button>}
      />,
    );
    expect(screen.getByRole("heading", { name: "Customers" })).toBeInTheDocument();
    expect(screen.getByText("Manage utility customers.")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "New Customer" })).toBeInTheDocument();
  });

  it("renders ErrorAlert with retry handler and SuccessBanner", async () => {
    const user = userEvent.setup();
    const onRetry = vi.fn();
    render(
      <>
        <ErrorAlert message="Failed to fetch" onRetry={onRetry} />
        <SuccessBanner message="Saved successfully" />
        <TenantRequiredState />
      </>,
    );

    expect(screen.getByRole("alert")).toHaveTextContent("Failed to fetch");
    await user.click(screen.getByRole("button", { name: "Retry" }));
    expect(onRetry).toHaveBeenCalledTimes(1);
    expect(screen.getByRole("status")).toHaveTextContent("Saved successfully");
    expect(screen.getByText(/Select an active tenant/i)).toBeInTheDocument();
  });

  it("formats StatusBadge statuses cleanly", () => {
    render(<StatusBadge status="IN_PROGRESS" />);
    expect(screen.getByText("IN PROGRESS")).toBeInTheDocument();
  });
});

describe("DataTable", () => {
  type Row = { code: string; name: string };
  const columns: ColumnDef<Row, unknown>[] = [
    { accessorKey: "code", header: "Code" },
    { accessorKey: "name", header: "Name" },
  ];

  it("filters rows using the search input", async () => {
    const user = userEvent.setup();
    render(
      <DataTable
        data={[
          { code: "C-01", name: "Addis Water" },
          { code: "C-02", name: "Adama Utility" },
        ]}
        columns={columns}
      />,
    );

    expect(screen.getByText("Addis Water")).toBeInTheDocument();
    expect(screen.getByText("Adama Utility")).toBeInTheDocument();

    await user.type(screen.getByPlaceholderText("Filter rows..."), "Adama");
    expect(screen.queryByText("Addis Water")).not.toBeInTheDocument();
    expect(screen.getByText("Adama Utility")).toBeInTheDocument();
  });
});

describe("DynamicForm", () => {
  const schema = z.object({
    name: z.string().trim().min(2, "Name must be at least 2 characters"),
  });

  it("validates with Zod before submitting", async () => {
    const user = userEvent.setup();
    const onSubmit = vi.fn();

    render(
      <DynamicForm
        schema={schema}
        fields={[{ name: "name", label: "Name", type: "text" }]}
        defaultValues={{ name: "" }}
        onSubmit={onSubmit}
      />,
    );

    await user.click(screen.getByRole("button", { name: "Save" }));
    expect(await screen.findByText("Name must be at least 2 characters")).toBeInTheDocument();
    expect(onSubmit).not.toHaveBeenCalled();

    await user.type(screen.getByLabelText("Name"), "Zone A");
    await user.click(screen.getByRole("button", { name: "Save" }));
    await waitFor(() => expect(onSubmit).toHaveBeenCalledWith({ name: "Zone A" }, expect.anything()));
  });
});

describe("ApprovalDialog", () => {
  it("requires a rejection reason before enabling Reject", async () => {
    const user = userEvent.setup();
    const onConfirm = vi.fn();
    render(
      <ApprovalDialog
        open
        actionType="reject"
        title="Reject Adjustment"
        description="Provide a reason."
        onCancel={vi.fn()}
        onConfirm={onConfirm}
      />,
    );

    const rejectBtn = screen.getByRole("button", { name: "Reject" });
    expect(rejectBtn).toBeDisabled();

    await user.type(screen.getByPlaceholderText("Enter reason..."), "Incorrect reading");
    expect(rejectBtn).toBeEnabled();

    await user.click(rejectBtn);
    expect(onConfirm).toHaveBeenCalledWith("Incorrect reading");
  });
});
