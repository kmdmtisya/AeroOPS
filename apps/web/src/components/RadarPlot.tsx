import { useMemo } from "react";
import { Plane } from "lucide-react";
import type { LivePositionView } from "../types";

interface GeoBounds {
  north: number;
  south: number;
  west: number;
  east: number;
}

function parseBounds(bounds: string | null): GeoBounds | null {
  if (!bounds) return null;
  const parts = bounds.split(",").map(Number);
  if (parts.length !== 4 || parts.some((n) => Number.isNaN(n))) return null;
  const [north, south, west, east] = parts;
  return { north, south, west, east };
}

/** The plotted view must cover wherever the positions actually are, not just the
 * configured airport box — a Sandbox-tier Flightradar24 token (see
 * docs/AEROOPS_EXECUTION_PLAN_PHASE9.md) returns fixed example aircraft that can be
 * anywhere on Earth, nowhere near the configured box. Without this, those points
 * project thousands of pixels outside the SVG viewport and nothing visible renders —
 * the fetch succeeds, the plot just shows nothing. Unioning the two means real,
 * in-box traffic (once on a live-data plan) still gets the airport box as context,
 * and today's out-of-box example data is still visible. */
function computeViewBounds(positions: LivePositionView[], configured: GeoBounds | null): GeoBounds {
  const lats = positions.map((p) => p.lat);
  const lons = positions.map((p) => p.lon);
  if (configured) {
    lats.push(configured.north, configured.south);
    lons.push(configured.west, configured.east);
  }
  if (lats.length === 0) {
    return configured ?? { north: 1, south: -1, west: -1, east: 1 };
  }
  const north = Math.max(...lats);
  const south = Math.min(...lats);
  const west = Math.min(...lons);
  const east = Math.max(...lons);
  const latPad = Math.max((north - south) * 0.15, 0.5);
  const lonPad = Math.max((east - west) * 0.15, 0.5);
  return { north: north + latPad, south: south - latPad, west: west - lonPad, east: east + lonPad };
}

const WIDTH = 640;
const HEIGHT = 420;
const PADDING = 24;

/**
 * Hand-rolled SVG scatter plot (equirectangular projection), not a tile-based map
 * library — same "custom SVG for what Recharts/a heavy dependency doesn't cover"
 * convention as StandDiagram's schematic stand grid/timeline. Avoids a new npm
 * dependency and an external map-tile network call for what's fundamentally a small,
 * fixed geographic box around one airport.
 *
 * Each aircraft's heading rotates the lucide Plane glyph around its own center; the
 * glyph's own default artwork points roughly north-by-northeast, so this is an
 * approximate visual, not a navigation-grade heading indicator.
 */
export function RadarPlot({
  positions,
  bounds,
  selectedId,
  onSelect,
}: {
  positions: LivePositionView[];
  bounds: string | null;
  selectedId: string | null;
  onSelect: (id: string) => void;
}) {
  const configuredBox = useMemo(() => parseBounds(bounds), [bounds]);
  const view = useMemo(() => computeViewBounds(positions, configuredBox), [positions, configuredBox]);

  const project = (lat: number, lon: number) => {
    const x = PADDING + ((lon - view.west) / (view.east - view.west)) * (WIDTH - PADDING * 2);
    const y = PADDING + ((view.north - lat) / (view.north - view.south)) * (HEIGHT - PADDING * 2);
    return { x, y };
  };

  const gridFractions = [0.25, 0.5, 0.75];
  const outOfConfiguredBox =
    configuredBox != null &&
    positions.some(
      (p) =>
        p.lat > configuredBox.north || p.lat < configuredBox.south || p.lon < configuredBox.west || p.lon > configuredBox.east
    );

  return (
    <div className="space-y-2">
      <svg
        viewBox={`0 0 ${WIDTH} ${HEIGHT}`}
        role="img"
        aria-label="Live aircraft positions"
        className="h-auto w-full rounded-lg border border-border bg-surface-sunken"
      >
        {gridFractions.map((f) => (
          <line
            key={`v${f}`}
            x1={PADDING + f * (WIDTH - PADDING * 2)}
            y1={PADDING}
            x2={PADDING + f * (WIDTH - PADDING * 2)}
            y2={HEIGHT - PADDING}
            className="stroke-border"
            strokeWidth={1}
          />
        ))}
        {gridFractions.map((f) => (
          <line
            key={`h${f}`}
            x1={PADDING}
            y1={PADDING + f * (HEIGHT - PADDING * 2)}
            x2={WIDTH - PADDING}
            y2={PADDING + f * (HEIGHT - PADDING * 2)}
            className="stroke-border"
            strokeWidth={1}
          />
        ))}
        <rect
          x={PADDING}
          y={PADDING}
          width={WIDTH - PADDING * 2}
          height={HEIGHT - PADDING * 2}
          fill="none"
          className="stroke-border"
          strokeWidth={1.5}
        />

        {configuredBox && (
          <>
            {(() => {
              const topLeft = project(configuredBox.north, configuredBox.west);
              const bottomRight = project(configuredBox.south, configuredBox.east);
              return (
                <rect
                  x={Math.min(topLeft.x, bottomRight.x)}
                  y={Math.min(topLeft.y, bottomRight.y)}
                  width={Math.abs(bottomRight.x - topLeft.x)}
                  height={Math.abs(bottomRight.y - topLeft.y)}
                  fill="none"
                  className="stroke-accent"
                  strokeDasharray="4 3"
                  strokeWidth={1.5}
                />
              );
            })()}
          </>
        )}

        {positions.map((p) => {
          const { x, y } = project(p.lat, p.lon);
          const isSelected = p.id === selectedId;
          const label = p.callsign ?? p.flightNumber ?? p.id.slice(0, 6);
          return (
            <g
              key={p.id}
              transform={`translate(${x}, ${y})`}
              onClick={() => onSelect(p.id)}
              className="cursor-pointer"
            >
              <title>
                {label} · {p.altitudeFt != null ? `${p.altitudeFt} ft` : "altitude unknown"} ·{" "}
                {p.groundSpeedKt != null ? `${p.groundSpeedKt} kt` : "speed unknown"}
              </title>
              <g transform={`rotate(${p.headingDegrees ?? 0})`}>
                <Plane x={-8} y={-8} size={16} className={isSelected ? "text-accent-strong" : "text-accent"} />
              </g>
              <text x={10} y={4} fontSize={10} className={isSelected ? "fill-accent-strong font-medium" : "fill-ink-muted"}>
                {label}
              </text>
            </g>
          );
        })}
      </svg>
      {configuredBox && (
        <p className="text-xs text-ink-faint">
          Dashed box is the configured airport area ({bounds}).{" "}
          {outOfConfiguredBox && "Aircraft shown outside it are Sandbox example data, not real local traffic."}
        </p>
      )}
    </div>
  );
}
