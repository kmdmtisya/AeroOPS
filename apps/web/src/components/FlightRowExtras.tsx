import { useQuery } from "@tanstack/react-query";
import { fetchFlightRisk, fetchTurnaroundForFlight } from "../api";
import { RiskBadge } from "./StatusBadges";

/**
 * Per-row risk/turnaround fetches reuse the existing single-flight endpoints as-is —
 * fine at this system's current scale (a handful of synthetic flights). This does not
 * scale to hundreds of visible rows without a batch endpoint; flagged in the portal
 * plan as a known future optimization, not built here (out of agreed backend scope).
 */
export function RiskCell({ flightLegId }: { flightLegId: string }) {
  const { data, isLoading } = useQuery({
    queryKey: ["flight", flightLegId, "risk"],
    queryFn: () => fetchFlightRisk(flightLegId),
  });

  if (isLoading || !data) return <span className="text-xs text-ink-faint">—</span>;
  return <RiskBadge level={data.level} lowConfidence={data.lowConfidence} />;
}

export function TurnaroundProgressCell({ flightLegId }: { flightLegId: string }) {
  const { data } = useQuery({
    queryKey: ["turnaround", flightLegId],
    queryFn: () => fetchTurnaroundForFlight(flightLegId),
  });

  if (!data) return <span className="text-xs text-ink-faint">Not started</span>;

  const total = data.tasks.length;
  const done = data.tasks.filter((t) => t.status === "COMPLETE").length;
  const pct = total === 0 ? 0 : Math.round((done / total) * 100);

  return (
    <div className="flex items-center gap-2">
      <div className="h-1.5 w-16 overflow-hidden rounded-full bg-surface-sunken">
        <div className="h-full rounded-full bg-accent" style={{ width: `${pct}%` }} />
      </div>
      <span className="text-xs text-ink-faint">
        {done}/{total}
      </span>
    </div>
  );
}
