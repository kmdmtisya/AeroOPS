import { useState } from "react";
import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import type { FlightOpsRouteInsightEntry } from "../../types";
import { NoDataNote } from "../QueryState";

/** Busiest origin cities (for arrivals) or destination cities (for departures), ranked.
 * City/name come from the backend's static airport-reference lookup — a code outside
 * that table still appears (ranked by its ICAO code), just without a city label, per the
 * "never fabricate" convention; it is not silently dropped from the ranking. */
export function RouteInsightsChart({
  origins,
  destinations,
  onBarClick,
}: {
  origins: FlightOpsRouteInsightEntry[];
  destinations: FlightOpsRouteInsightEntry[];
  onBarClick?: (entry: FlightOpsRouteInsightEntry) => void;
}) {
  const [direction, setDirection] = useState<"inbound" | "outbound">("inbound");
  const entries = direction === "inbound" ? origins : destinations;

  const data = entries.map((e) => ({
    label: e.city ?? e.icaoCode,
    sublabel: e.city ? e.icaoCode : "City not available",
    count: e.flightCount,
    entry: e,
  }));

  return (
    <div>
      <div className="mb-2 flex justify-end gap-1 text-xs">
        {(["inbound", "outbound"] as const).map((d) => (
          <button
            key={d}
            onClick={() => setDirection(d)}
            className={`rounded-full px-2 py-0.5 ${
              direction === d ? "bg-accent-soft text-accent-strong" : "text-ink-faint hover:bg-surface-sunken"
            }`}
          >
            {d === "inbound" ? "Top origins (inbound)" : "Top destinations (outbound)"}
          </button>
        ))}
      </div>
      {data.length === 0 ? (
        <NoDataNote reason={`no ${direction === "inbound" ? "arrivals" : "departures"} in this range`} />
      ) : (
        <ResponsiveContainer width="100%" height={Math.max(160, data.length * 32)}>
          <BarChart
            data={data}
            layout="vertical"
            aria-label={direction === "inbound" ? "Top origin cities" : "Top destination cities"}
            onClick={(e) => {
              const entry = e?.activePayload?.[0]?.payload?.entry as FlightOpsRouteInsightEntry | undefined;
              if (entry) onBarClick?.(entry);
            }}
          >
            <CartesianGrid strokeDasharray="3 3" className="stroke-border" />
            <XAxis type="number" tick={{ fontSize: 11 }} allowDecimals={false} />
            <YAxis type="category" dataKey="label" tick={{ fontSize: 11 }} width={110} />
            <Tooltip
              formatter={(value: number, _name, entry) => [`${value} flights`, (entry.payload as (typeof data)[number]).sublabel]}
            />
            <Bar dataKey="count" fill="var(--color-accent)" radius={[0, 3, 3, 0]} cursor="pointer" />
          </BarChart>
        </ResponsiveContainer>
      )}
    </div>
  );
}
