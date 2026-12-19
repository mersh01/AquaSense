"use client";

import { DynamicForm, ErrorAlert, SuccessBanner } from "@/components/shared";
import { useMutation } from "@tanstack/react-query";
import { z } from "zod";

const coordinates = z.object({
  latitude: z.number().min(-90).max(90),
  longitude: z.number().min(-180).max(180),
});

export function LocationEditor({ title, latitude, longitude, save, sync }: {
  title: string;
  latitude?: number | null;
  longitude?: number | null;
  save: (position: z.infer<typeof coordinates> & { locationSource: string }) => Promise<void>;
  sync?: () => Promise<unknown>;
}) {
  const change = useMutation({
    mutationFn: async (position: z.infer<typeof coordinates> | null) => {
      if (position) {
        await save({ ...position, locationSource: "FIELD_SURVEY" });
        return "Location saved.";
      }
      if (!sync) throw new Error("Map sync unavailable.");
      await sync();
      return "Saved location synced to the map.";
    },
  });
  return (
    <section className="panel space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="font-semibold">{title}</h2>
        {sync && <button className="text-sm text-sky-800 hover:underline disabled:opacity-50" type="button"
          disabled={change.isPending || latitude == null || longitude == null}
          onClick={() => change.mutate(null)}>Sync to map</button>}
      </div>
      <ErrorAlert message={change.error?.message} />
      <SuccessBanner message={change.data} />
      <DynamicForm<z.infer<typeof coordinates>> key={`${latitude},${longitude}`} schema={coordinates}
        defaultValues={{ latitude: latitude ?? undefined, longitude: longitude ?? undefined }}
        fields={[
          { name: "latitude", type: "number", label: "Latitude", min: -90, max: 90, step: "any" },
          { name: "longitude", type: "number", label: "Longitude", min: -180, max: 180, step: "any" },
        ]}
        onSubmit={(values) => change.mutate(values)} busy={change.isPending} submitLabel="Save location" />
    </section>
  );
}
