import { useQueryClient } from "@tanstack/react-query";
import { z } from "zod";

export const readingSchema = z.object({
  readingValue: z.number().nonnegative(),
  readingUnit: z.enum(["m3", "L", "gal"]),
});

export const readingUnits = readingSchema.shape.readingUnit.options.map((value) => ({ label: value, value }));

export function useRefreshReadings(tenantId: string, deviceId: string) {
  const client = useQueryClient();
  return () => Promise.all([
    client.invalidateQueries({ queryKey: ["telemetry", tenantId, deviceId] }),
    client.invalidateQueries({ queryKey: ["devices", tenantId, "registry"] }),
    client.invalidateQueries({ queryKey: ["consumption", tenantId] }),
  ]);
}
