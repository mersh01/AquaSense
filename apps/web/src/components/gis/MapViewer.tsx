"use client";

import { useEffect, useState, type ComponentType } from "react";

export type MapViewerPoint = {
  id: string;
  name: string;
  assetType: string;
  latitude: number;
  longitude: number;
};

export type MapViewerCluster = {
  latitude: number;
  longitude: number;
  pointCount: number;
};

export type MapViewerBoundary = {
  id: string;
  name: string;
  boundaryGeojson: Record<string, unknown>;
};

type MapViewerProps = {
  minLat: number;
  maxLat: number;
  minLon: number;
  maxLon: number;
  points: MapViewerPoint[];
  clusters: MapViewerCluster[];
  boundaries?: MapViewerBoundary[];
};

export function MapViewer(props: MapViewerProps) {
  const [StreetMap, setStreetMap] = useState<ComponentType<MapViewerProps> | null>(null);

  useEffect(() => {
    let cancelled = false;
    void import("./StreetMap").then((mod) => {
      if (!cancelled) setStreetMap(() => mod.StreetMap);
    });
    return () => {
      cancelled = true;
    };
  }, []);

  return (
    <div className="space-y-2">
      <div
        role="region"
        aria-label="Street map"
        className="overflow-hidden rounded-lg border border-slate-200 bg-slate-100"
      >
        {StreetMap ? (
          <StreetMap {...props} />
        ) : (
          <div className="flex h-[420px] items-center justify-center text-sm text-slate-600">
            Loading street map…
          </div>
        )}
      </div>
      <p className="text-xs text-slate-500">
        Street map with OpenStreetMap tiles. Pan and zoom to inspect assets and service boundaries.
      </p>
    </div>
  );
}
