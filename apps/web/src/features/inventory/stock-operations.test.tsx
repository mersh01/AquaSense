import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { expect, it } from "vitest";
import { StockOperations } from "./stock-operations";

it("offers custody holdings for issue and links warehouse issue to material requests", async () => {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <StockOperations
        tenantId="north"
        move
        serial={false}
        items={[{
          id: "part", itemCode: "V1", name: "Valve", category: "PART", unitOfMeasure: "EACH",
          tracksSerial: false, minimumStock: null, status: "ACTIVE",
        }]}
        locations={[
          { id: "store", organizationUnitId: "org", name: "Main", code: "WH", status: "ACTIVE", locationType: "WAREHOUSE" },
          { id: "held", organizationUnitId: "org", name: "Tech holding", code: "CUSTODY-1", status: "ACTIVE", locationType: "CUSTODY" },
        ]}
      />
    </QueryClientProvider>,
  );
  const user = userEvent.setup();
  await user.click(screen.getByRole("button", { name: "Issue" }));
  expect(screen.getByText(/material requests/i)).toBeInTheDocument();
  expect(screen.getByRole("link", { name: "material requests" })).toHaveAttribute("href", "#material-requests");
  await user.click(screen.getByLabelText("Location"));
  expect(screen.getByRole("button", { name: "CUSTODY-1 · Tech holding" })).toBeInTheDocument();
  expect(screen.queryByRole("button", { name: "WH · Main" })).toBeNull();
});
