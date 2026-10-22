import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import { useMemo } from "react";
import type { FlightView } from "../../types";
import { NoDataNote } from "../QueryState";

const BUCKET_LABELS = ["<30m", "30-45m", "45-60m", "60-90m", "90m+"];

function bucketFor(minutes: number): string {
  if (minutes < 30) return BUCKET_LABELS[0];
  if (minutes < 45) return BUCKET_LABELS[1];
  if (minutes < 60) return BUCKET_LABELS[2];
  if (minutes < 90) return BUCKET_LABELS[3];
  return BUCKET_LABELS[4];
}

/** Only flights with both actualOnBlock and actualOffBlock recorded count — a flight
 * still mid-turnaround has no real duration yet, and treating a missing actual time
 * as "0 minutes" would misrepresent it as an impossibly fast turnaround. */
export function TurnaroundDurationChart({ flights }: { flights: FlightView[] }) {
  const completed = useMemo(
    () => flights.filter((f) => f.actualOnBlock && f.actualOffBlock),
    [flights]
  );

  const data = useMemo(() => {
    const counts = new Map(BUCKET_LABELS.map((label) => [label, 0]));
    for (const f of completed) {
      const minutes = (new Date(f.actualOffBlock!).getTime() - new Date(f.actualOnBlock!).getTime()) / 60_000;
      const bucket = bucketFor(minutes);
      counts.set(bucket, (counts.get(bucket) ?? 0) + 1);
    }
    return BUCKET_LABELS.map((label) => ({ bucket: label, count: counts.get(label) ?? 0 }));
  }, [completed]);

  if (completed.length === 0) {
    return <NoDataNote reason="no flights have both actual on-block and off-block times recorded yet" />;
  }

  return (
    <ResponsiveContainer width="100%" height={220}>
      <BarChart data={data} aria-label="Turnaround duration distribution, actual on-block to off-block">
        <CartesianGrid strokeDasharray="3 3" className="stroke-border" />
        <XAxis dataKey="bucket" tick={{ fontSize: 11 }} />
        <YAxis tick={{ fontSize: 11 }} allowDecimals={false} />
        <Tooltip />
        <Bar dataKey="count" fill="var(--color-accent)" name="Flights" radius={[3, 3, 0, 0]} />
      </BarChart>
    </ResponsiveContainer>
  );
}
