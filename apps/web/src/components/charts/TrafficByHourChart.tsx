import { useState } from "react";
import { Bar, BarChart, CartesianGrid, Legend, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import type { FlightOpsHourlyTrafficPoint } from "../../types";
import { NoDataNote } from "../QueryState";

/** Scheduled vs. actual arrivals/departures by airport-local hour-of-day — fed from the
 * backend's own hourly aggregation (FlightOpsMetricsService), never computed client-side,
 * so this always agrees with the KPI strip above it. Scheduled and actual (block-time)
 * movement counts are shown as two separate toggleable series — the spec's own
 * instruction never to combine block and runway movement definitions in one unnamed
 * metric, extended here to also keep "scheduled" and "actual" visually distinct rather
 * than implicitly merged. */
export function TrafficByHourChart({
  data,
  onBarClick,
}: {
  data: FlightOpsHourlyTrafficPoint[];
  onBarClick?: (hour: number) => void;
}) {
  const [mode, setMode] = useState<"scheduled" | "actual">("scheduled");

  const total = data.reduce((sum, p) => sum + p.scheduledArrivals + p.scheduledDepartures, 0);
  if (total === 0) return <NoDataNote reason="no flights with a scheduled block time in this range" />;

  const chartData = data.map((p) => ({
    hour: `${String(p.hour).padStart(2, "0")}:00`,
    hourValue: p.hour,
    arrivals: mode === "scheduled" ? p.scheduledArrivals : p.actualArrivals,
    departures: mode === "scheduled" ? p.scheduledDepartures : p.actualDepartures,
  }));

  return (
    <div>
      <div className="mb-2 flex justify-end gap-1 text-xs">
        {(["scheduled", "actual"] as const).map((m) => (
          <button
            key={m}
            onClick={() => setMode(m)}
            className={`rounded-full px-2 py-0.5 ${
              mode === m ? "bg-accent-soft text-accent-strong" : "text-ink-faint hover:bg-surface-sunken"
            }`}
          >
            {m === "scheduled" ? "Scheduled" : "Actual (block time)"}
          </button>
        ))}
      </div>
      <ResponsiveContainer width="100%" height={240}>
        <BarChart
          data={chartData}
          aria-label={`Flights by airport-local hour (${mode})`}
          onClick={(e) => {
            const hour = e?.activePayload?.[0]?.payload?.hourValue;
            if (typeof hour === "number") onBarClick?.(hour);
          }}
        >
          <CartesianGrid strokeDasharray="3 3" className="stroke-border" />
          <XAxis dataKey="hour" tick={{ fontSize: 11 }} interval={2} />
          <YAxis tick={{ fontSize: 11 }} allowDecimals={false} />
          <Tooltip />
          <Legend wrapperStyle={{ fontSize: 12 }} />
          <Bar dataKey="arrivals" fill="var(--color-accent)" name="Arrivals" radius={[3, 3, 0, 0]} cursor="pointer" />
          <Bar dataKey="departures" fill="var(--color-success)" name="Departures" radius={[3, 3, 0, 0]} cursor="pointer" />
        </BarChart>
      </ResponsiveContainer>
    </div>
  );
}
