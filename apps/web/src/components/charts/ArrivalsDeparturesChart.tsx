import { Bar, BarChart, CartesianGrid, Legend, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import { useMemo } from "react";
import type { FlightView } from "../../types";
import { NoDataNote } from "../QueryState";

/** Arrivals/departures by hour, bucketed on each flight's scheduled on/off-block hour
 * (not actual — scheduled is always present, actual often isn't yet). */
export function ArrivalsDeparturesChart({ flights }: { flights: FlightView[] }) {
  const data = useMemo(() => {
    const buckets = Array.from({ length: 24 }, (_, hour) => ({ hour: `${String(hour).padStart(2, "0")}:00`, arrivals: 0, departures: 0 }));
    for (const f of flights) {
      if (f.scheduledOnBlock) {
        const hour = new Date(f.scheduledOnBlock).getUTCHours();
        buckets[hour].arrivals += 1;
      }
      if (f.scheduledOffBlock) {
        const hour = new Date(f.scheduledOffBlock).getUTCHours();
        buckets[hour].departures += 1;
      }
    }
    return buckets;
  }, [flights]);

  if (flights.length === 0) return <NoDataNote reason="no flights in the selected window" />;

  return (
    <ResponsiveContainer width="100%" height={240}>
      <BarChart data={data} aria-label="Arrivals and departures by scheduled hour (UTC)">
        <CartesianGrid strokeDasharray="3 3" className="stroke-border" />
        <XAxis dataKey="hour" tick={{ fontSize: 11 }} interval={2} />
        <YAxis tick={{ fontSize: 11 }} allowDecimals={false} />
        <Tooltip />
        <Legend wrapperStyle={{ fontSize: 12 }} />
        <Bar dataKey="arrivals" fill="var(--color-accent)" name="Arrivals (sched. on-block)" radius={[3, 3, 0, 0]} />
        <Bar dataKey="departures" fill="var(--color-success)" name="Departures (sched. off-block)" radius={[3, 3, 0, 0]} />
      </BarChart>
    </ResponsiveContainer>
  );
}
