"use client";

import { DynamicForm, ErrorAlert, SuccessBanner } from "@/components/shared";
import { createServiceBoundary } from "@/lib/api/gis";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { z } from "zod";

const schema = z.object({
  name: z.string().trim().min(1, "Enter a boundary name").max(200),
  boundaryGeojson: z.string().trim().min(2, "Paste a GeoJSON polygon"),
});

const sample = JSON.stringify({
  type: "Polygon",
  coordinates: [[[38.7, 8.9], [38.8, 8.9], [38.8, 9.0], [38.7, 9.0], [38.7, 8.9]]],
}, null, 2);

export function CreateBoundary({ tenantId, unit }: { tenantId: string; unit: string }) {
  const client = useQueryClient();
  const [revision, setRevision] = useState(0);
  const create = useMutation({
    mutationFn: (input: z.infer<typeof schema>) => {
      let geometry: Record<string, unknown>;
      try {
        geometry = JSON.parse(input.boundaryGeojson) as Record<string, unknown>;
      } catch {
        throw new Error("Boundary GeoJSON must be valid JSON.");
      }
      return createServiceBoundary(tenantId, { organizationUnitId: unit, name: input.name, boundaryGeojson: geometry });
    },
    onSuccess: () => {
      setRevision((value) => value + 1);
      return client.invalidateQueries({ queryKey: ["gis", tenantId, "boundaries"] });
    },
  });
  return (
    <section className="space-y-3">
      <h3 className="font-medium">New service boundary</h3>
      <SuccessBanner message={create.data && `Created ${create.data.name}.`} />
      <ErrorAlert message={create.error?.message} />
      <DynamicForm key={revision} schema={schema} defaultValues={{ boundaryGeojson: sample }}
        busy={create.isPending} submitLabel="Create boundary" onSubmit={(values) => create.mutate(values)}
        fields={[
          { name: "name", label: "Name", type: "text", colSpan: 2 },
          { name: "boundaryGeojson", label: "GeoJSON polygon", type: "textarea", colSpan: 2 },
        ]} />
    </section>
  );
}