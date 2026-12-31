import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { useState } from "react";
import { describe, expect, it, vi } from "vitest";
import { SearchableSelect } from "./searchable-select";

describe("SearchableSelect", () => {
  it("filters the given options when server search is not configured", async () => {
    const user = userEvent.setup();
    render(
      <SearchableSelect
        options={[{ value: "n", label: "North" }, { value: "s", label: "South" }]}
        value={null}
        onChange={vi.fn()}
      />,
    );
    await user.click(screen.getByRole("button", { name: "Select an option..." }));
    await user.type(screen.getByLabelText("Search..."), "sou");
    expect(screen.queryByRole("button", { name: "North" })).toBeNull();
    expect(screen.getByRole("button", { name: "South" })).toBeInTheDocument();
  });

  it("asks the server after typing and shows loading, empty and error states", async () => {
    const user = userEvent.setup();
    const onSearch = vi.fn();
    const { rerender } = render(
      <SearchableSelect
        options={[{ value: "a", label: "Alpha" }]}
        value={null}
        onChange={vi.fn()}
        onSearch={onSearch}
        debounceMs={0}
      />,
    );
    await user.click(screen.getByRole("button", { name: "Select an option..." }));
    await waitFor(() => expect(onSearch).toHaveBeenCalledWith(""));
    await user.type(screen.getByLabelText("Search..."), "zz");
    await waitFor(() => expect(onSearch).toHaveBeenCalledWith("zz"));
    expect(screen.getByRole("button", { name: "Alpha" })).toBeInTheDocument();

    rerender(
      <SearchableSelect options={[]} value={null} onChange={vi.fn()} onSearch={onSearch} loading debounceMs={0} />,
    );
    expect(screen.getByText("Loading…")).toBeInTheDocument();

    rerender(
      <SearchableSelect options={[]} value={null} onChange={vi.fn()} onSearch={onSearch} debounceMs={0} emptyMessage="No records match" />,
    );
    expect(screen.getByText("No records match")).toBeInTheDocument();

    rerender(
      <SearchableSelect options={[]} value={null} onChange={vi.fn()} onSearch={onSearch} error="Search failed" debounceMs={0} />,
    );
    expect(screen.getByRole("alert")).toHaveTextContent("Search failed");
  });

  it("keeps the saved selection label when it is missing from the current results", async () => {
    const user = userEvent.setup();
    function Harness() {
      const [value, setValue] = useState<string | null>(null);
      const [options, setOptions] = useState([{ value: "keep", label: "Kept meter" }]);
      return (
        <>
          <SearchableSelect options={options} value={value} onChange={setValue} onSearch={() => undefined} debounceMs={0} />
          <button type="button" onClick={() => setOptions([{ value: "other", label: "Other meter" }])}>Replace results</button>
        </>
      );
    }
    render(<Harness />);
    await user.click(screen.getByRole("button", { name: "Select an option..." }));
    await user.click(screen.getByRole("button", { name: "Kept meter" }));
    await user.click(screen.getByRole("button", { name: "Replace results" }));
    expect(screen.getByRole("button", { name: "Kept meter" })).toBeInTheDocument();
  });
});
