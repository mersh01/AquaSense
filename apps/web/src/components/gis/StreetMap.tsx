"use client";

import type { GeoJsonObject } from "geojson";
import type { LatLngBoundsExpression, LatLngExpression } from "leaflet";
import { useEffect } from "react";
import { CircleMarker, GeoJSON, MapContainer, Popup, TileLayer, Tooltip, useMap } from "react-leaflet";
import "leaflet/dist/leaflet.css";
import type { MapViewerBoundary, MapViewerCluster, MapViewerPoint } from "./MapViewer";

const TILE_URL =
  process.env.NEXT_PUBLIC_MAP_TILE_URL ?? "https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png";
const TILE_ATTRIBUTION =
  process.env.NEXT_PUBLIC_MAP_TILE_ATTRIBUTION ??
  '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors';

type StreetMapProps = {
  minLat: number;
  maxLat: number;
  minLon: number;
  maxLon: number;
  points: MapViewerPoint[];
  clusters: MapViewerCluster[];
  boundaries?: MapViewerBoundary[];
};

function FitBounds({ bounds }: { bounds: LatLngBoundsExpression }) {
  const map = useMap();
  useEffect(() => {
    map.fitBounds(bounds, { padding: [28, 28], maxZoom: 16 });
    map.invalidateSize();
  }, [bounds, map]);
  return null;
}

function asGeoJson(value: Record<string, unknown>): GeoJsonObject | null {
  const type = value.type;
  if (typeof type !== "string") return null;
  return value as unknown as GeoJsonObject;
}

export function StreetMap({
  minLat,
  maxLat,
  minLon,
  maxLon,
  points,
  clusters,
  boundaries = [],
}: StreetMapProps) {
  const south = Math.min(minLat, maxLat);
  const north = Math.max(minLat, maxLat);
  const west = Math.min(minLon, maxLon);
  const east = Math.max(minLon, maxLon);
  const bounds: LatLngBoundsExpression = [
    [south, west],
    [north, east],
  ];
  const center: LatLngExpression = [(south + north) / 2, (west + east) / 2];

  return (
    <MapContainer
      center={center}
      zoom={13}
      className="h-[420px] w-full"
      scrollWheelZoom
      attributionControl
    >
      <TileLayer url={TILE_URL} attribution={TILE_ATTRIBUTION} />
      <FitBounds bounds={bounds} />
      {boundaries.map((boundary) => {
        const data = asGeoJson(boundary.boundaryGeojson);
        if (!data) return null;
        return (
          <GeoJSON
            key={boundary.id}
            data={data}
            style={{ color: "#0369a1", weight: 2, fillOpacity: 0.08 }}
          />
        );
      })}
      {points.map((point) => (
        <CircleMarker
          key={point.id}
          center={[point.latitude, point.longitude]}
          radius={8}
          pathOptions={{ color: "#0c4a6e", fillColor: "#0369a1", fillOpacity: 0.95, weight: 2 }}
        >
          <Tooltip direction="top" offset={[0, -6]}>
            {point.name}
          </Tooltip>
          <Popup>
            <strong>{point.name}</strong>
            <br />
            {point.assetType}
          </Popup>
        </CircleMarker>
      ))}
      {clusters.map((cluster, index) => (
        <CircleMarker
          key={`cluster-${index}`}
          center={[cluster.latitude, cluster.longitude]}
          radius={Math.min(18, 8 + cluster.pointCount * 2)}
          pathOptions={{ color: "#115e59", fillColor: "#0f766e", fillOpacity: 0.9, weight: 2 }}
        >
          <Tooltip direction="top" offset={[0, -6]}>
            {cluster.pointCount} assets
          </Tooltip>
          <Popup>{cluster.pointCount} nearby assets</Popup>
        </CircleMarker>
      ))}
    </MapContainer>
  );
}
