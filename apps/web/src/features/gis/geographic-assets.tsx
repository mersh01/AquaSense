import {
  DataTable, DynamicForm, EmptyState, ErrorAlert, LoadingState, MapViewer, OrganizationSelector,
} from "@/components/shared";
import {
  getMapFeatures, listGeographicAssets, listServiceBoundaries, type BoundingBox, type GeographicAsset,
} from "@/lib/api/gis";
import { CreateBoundary } from "./create-boundary";
import { listOrganizationUnits } from "@/lib/api/organization";
import { useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { useQuery } from "@tanstack/react-query";
import type { ColumnDef } from "@tanstack/react-table";
import { useMemo, useState } from "react";
import { z } from "zod";
import { AssetHistory, CreatePoint } from "./point-location";

const lat = z.number().min(-90).max(90);
const lon = z.number().min(-180).max(180);
const boundsSchema = z.object({ minLat: lat, maxLat: lat, minLon: lon, maxLon: lon })
  .refine((box) => box.minLat < box.maxLat, { path: ["maxLat"], message: "North must be above south." })
  .refine((box) => box.minLon < box.maxLon, { path: ["maxLon"], message: "East must be greater than west." });

function fitPoints(assets: GeographicAsset[]): BoundingBox | undefined {
  const points = assets.filter((a) => a.geometryType === "POINT" && a.latitude != null && a.longitude != null);
  if (!points.length) return;
  const latitudes = points.map((a) => a.latitude!);
  const longitudes = points.map((a) => a.longitude!);
  return {
    minLat: Math.max(-90, Math.min(...latitudes) - 0.05), maxLat: Math.min(90, Math.max(...latitudes) + 0.05),
    minLon: Math.max(-180, Math.min(...longitudes) - 0.05), maxLon: Math.min(180, Math.max(...longitudes) + 0.05),
  };
}

export function GeographicAssets({ tenantId }: { tenantId: string }) {
  const access = useTenantPermissions(tenantId);
  const [unit, setUnit] = useState<string | null>(null);
  const units = useQuery({
    queryKey: ["organization-units", tenantId], queryFn: () => listOrganizationUnits(tenantId),
    enabled: access.can(Permission.organizationRead),
  });
  // Like the previous GIS editor, only grant writes with verified permissions.
  const manage = !access.isFallback && access.can(Permission.gisAssetManage);
  return (
    <>
      {access.can(Permission.organizationRead) && (
        <section className="panel space-y-3">
          <label className="block max-w-md text-sm">Organization unit
            <OrganizationSelector units={units.data ?? []} value={unit} disabled={units.isPending}
              onChange={setUnit} emptyLabel="All accessible units" />
          </label>
          <ErrorAlert message={units.error?.message} onRetry={() => void units.refetch()} />
          {manage && (unit ? <CreatePoint key={unit} tenantId={tenantId} unit={unit} />
            : <p className="text-sm text-slate-600">Select a unit to add a point asset.</p>)}
        </section>
      )}
      <AssetMap key={unit} tenantId={tenantId} unit={unit ?? undefined} manage={manage} />
      {access.can(Permission.gisBoundaryRead) && <Boundaries key={`boundaries-${unit}`} tenantId={tenantId} unit={unit ?? undefined}
        manage={!access.isFallback && access.can(Permission.gisBoundaryManage)} />}
    </>
  );
}

function AssetMap({ tenantId, unit, manage }: { tenantId: string; unit?: string; manage: boolean }) {
  const [page, setPage] = useState(0);
  const [filter, setFilter] = useState<BoundingBox>();
  const [cluster, setCluster] = useState(true);
  const [subtree, setSubtree] = useState(true);
  const [selected, setSelected] = useState<string | null>(null);
  // Preserve keyboard focus on asset links when the independent map query finishes.
  const columns = useMemo<ColumnDef<GeographicAsset>[]>(() => [
    { accessorKey: "name", header: "Name", cell: ({ row }) => (
      <button className="text-sky-800 underline" onClick={() => setSelected(row.original.id)}>{row.original.name}</button>
    ) },
    { accessorKey: "assetType", header: "Type" }, { accessorKey: "geometryType", header: "Geometry" },
    { header: "Coordinates", accessorFn: (a) => a.geometryType === "POINT" ? `${a.latitude}, ${a.longitude}` : "GeoJSON" },
    { accessorKey: "locationSource", header: "Source" },
  ], []);
  const assets = useQuery({
    queryKey: ["gis", tenantId, "assets", unit, page, filter],
    queryFn: () => listGeographicAssets(tenantId, { organizationUnitId: unit, page, size: 20, bounds: filter }),
  });
  const asset = assets.data?.content.find((a) => a.id === selected);
  const bounds = filter ?? fitPoints(assets.data?.content ?? []);
  const map = useQuery({
    queryKey: ["gis", tenantId, "map", unit, cluster, subtree, bounds],
    queryFn: () => getMapFeatures(tenantId, {
      ...bounds!, organizationUnitId: unit, includeSubtree: subtree, cluster, clusterCellDegrees: 0.02,
    }),
    enabled: Boolean(bounds),
  });
  function apply(next?: BoundingBox) {
    setFilter(next);
    setPage(0);
    setSelected(null);
  }
  return (
    <>
      <section className="panel space-y-4">
        <div className="flex flex-wrap items-center gap-4 text-sm">
          <h2 className="text-base font-semibold">Street map</h2>
          <label><input type="checkbox" checked={cluster} onChange={(e) => setCluster(e.target.checked)} /> Cluster nearby points</label>
          {unit && <label><input type="checkbox" checked={subtree} onChange={(e) => setSubtree(e.target.checked)} /> Include descendants on map</label>}
        </div>
        <details>
          <summary className="cursor-pointer text-sm text-sky-800">Bounding box · {filter ? "Custom area" : "Fit current page"}</summary>
          <DynamicForm key={JSON.stringify(bounds)} schema={boundsSchema} defaultValues={bounds} className="mt-3"
            submitLabel="Filter points" onSubmit={(values) => apply(values)} fields={[
              { name: "minLat", label: "South latitude", type: "number", step: "any" },
              { name: "maxLat", label: "North latitude", type: "number", step: "any" },
              { name: "minLon", label: "West longitude", type: "number", step: "any" },
              { name: "maxLon", label: "East longitude", type: "number", step: "any" },
            ]} />
        </details>
        {filter && <button className="control" onClick={() => apply()}>Clear bounding box</button>}
        {assets.isPending || map.isLoading ? <LoadingState label="Loading map…" />
          : map.error ? <ErrorAlert message={map.error.message} onRetry={() => void map.refetch()} />
          : map.data ? <MapViewer {...map.data} />
          : <EmptyState title="No points to show" description="Enter a bounding box or select a page with point assets." />}
      </section>
      <section className="panel space-y-3">
        <h2 className="font-semibold">{filter ? "Points in the bounding box" : "Point & vector assets"}</h2>
        {assets.error ? <ErrorAlert message={assets.error.message} onRetry={() => void assets.refetch()} /> : (
          <DataTable data={assets.data?.content ?? []} loading={assets.isPending} pageSize={20}
            searchPlaceholder="Filter this page of assets" onRowClick={(a) => setSelected(a.id)}
            serverPage={{ index: page, count: assets.data?.totalPages ?? 0, total: assets.data?.totalElements ?? 0, onChange: setPage }}
            columns={columns} />
        )}
      </section>
      {asset && !assets.error && (
        <AssetHistory key={asset.id} tenantId={tenantId} asset={asset} manage={manage} close={() => setSelected(null)} />
      )}
    </>
  );
}

function Boundaries({ tenantId, unit, manage }: { tenantId: string; unit?: string; manage: boolean }) {
  const [page, setPage] = useState(0);
  const boundaries = useQuery({
    queryKey: ["gis", tenantId, "boundaries", unit, page],
    queryFn: () => listServiceBoundaries(tenantId, { organizationUnitId: unit, page, size: 20 }),
  });
  return (
    <section className="panel space-y-3">
      <h2 className="font-semibold">Service boundaries</h2>
      {manage && (unit ? <CreateBoundary key={unit} tenantId={tenantId} unit={unit} />
        : <p className="text-sm text-slate-600">Select a unit to add a service boundary.</p>)}
      {boundaries.error ? <ErrorAlert message={boundaries.error.message} onRetry={() => void boundaries.refetch()} /> : (
        <DataTable data={boundaries.data?.content ?? []} loading={boundaries.isPending} pageSize={20}
          searchPlaceholder="Filter this page of boundaries"
          serverPage={{ index: page, count: boundaries.data?.totalPages ?? 0, total: boundaries.data?.totalElements ?? 0, onChange: setPage }}
          columns={[
            { accessorKey: "name", header: "Boundary" },
            { header: "Geometry", accessorFn: (b) => String(b.boundaryGeojson.type ?? "Polygon") },
            { accessorKey: "organizationUnitId", header: "Organization unit", cell: ({ row }) =>
              row.original.organizationUnitName ?? row.original.organizationUnitId },
          ]} />
      )}
    </section>
  );
}
