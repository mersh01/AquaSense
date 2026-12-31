import { render, screen } from "@testing-library/react";
import { expect, it, vi } from "vitest";
import { MapViewer } from "./MapViewer";

vi.mock("./StreetMap", () => ({
  StreetMap: ({ points }: { points: { name: string }[] }) => (
    <div>{points.map((point) => point.name).join(", ")}</div>
  ),
}));

it("loads the street map and plots the supplied assets", async () => {
  render(
    <MapViewer
      minLat={8}
      maxLat={10}
      minLon={37}
      maxLon={39}
      points={[{ id: "a", name: "Meter 1", assetType: "METER", latitude: 9, longitude: 38 }]}
      clusters={[]}
    />,
  );

  expect(screen.getByRole("region", { name: "Street map" })).toBeInTheDocument();
  expect(await screen.findByText("Meter 1")).toBeInTheDocument();
  expect(screen.getByText(/OpenStreetMap tiles/)).toBeInTheDocument();
});
