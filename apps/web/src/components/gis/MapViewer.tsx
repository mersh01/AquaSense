"use client";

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

type MapViewerProps = {
  minLat: number;
  maxLat: number;
  minLon: number;
  maxLon: number;
  points: MapViewerPoint[];
  clusters: MapViewerCluster[];
};

function project(
  lat: number,
  lon: number,
  bounds: { minLat: number; maxLat: number; minLon: number; maxLon: number },
  width: number,
  height: number,
) {
  const latSpan = bounds.maxLat - bounds.minLat || 0.001;
  const lonSpan = bounds.maxLon - bounds.minLon || 0.001;
  const x = ((lon - bounds.minLon) / lonSpan) * width;
  const y = height - ((lat - bounds.minLat) / latSpan) * height;
  return { x, y };
}

export function MapViewer({ minLat, maxLat, minLon, maxLon, points, clusters }: MapViewerProps) {
  const width = 640;
  const height = 360;
  const bounds = { minLat, maxLat, minLon, maxLon };

  return (
    <div className="overflow-x-auto rounded-lg border border-slate-200 bg-slate-50 p-2">
      <svg
        viewBox={`0 0 ${width} ${height}`}
        className="h-auto w-full min-w-[320px] max-w-3xl"
        role="img"
        aria-label="Geographic map preview"
      >
        <rect x={0} y={0} width={width} height={height} fill="#e2e8f0" />
        {points.map((point) => {
          const { x, y } = project(point.latitude, point.longitude, bounds, width, height);
          return (
            <g key={point.id}>
              <circle cx={x} cy={y} r={6} fill="#0369a1" />
              <title>{`${point.name} (${point.assetType})`}</title>
            </g>
          );
        })}
        {clusters.map((cluster, index) => {
          const { x, y } = project(cluster.latitude, cluster.longitude, bounds, width, height);
          const radius = Math.min(18, 8 + cluster.pointCount * 2);
          return (
            <g key={`cluster-${index}`}>
              <circle cx={x} cy={y} r={radius} fill="#0f766e" opacity={0.85} />
              <text
                x={x}
                y={y + 4}
                textAnchor="middle"
                fontSize="11"
                fill="white"
                fontWeight="600"
              >
                {cluster.pointCount}
              </text>
            </g>
          );
        })}
      </svg>
      <p className="mt-2 text-xs text-slate-500">
        Preview uses the selected bounding box. Pan/zoom map tiles are planned when PostGIS-backed tiles land
        (KI-09).
      </p>
    </div>
  );
}