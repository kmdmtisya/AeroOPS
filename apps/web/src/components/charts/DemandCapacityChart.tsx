import { CartesianGrid, Legend, Line, LineChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import type { HourlyDemandCapacityPointView } from "../../types";
import { NoDataNote } from "../QueryState";

/**
 * Hour-by-hour required vs. assigned headcount for a terminal/date — a deliberate
 * simplification combining every work area's role/equipment counts into one line each (see
 * HourlyDemandCapacityPointView's own doc comment); the per-work-area breakdown with correct
 * unit separation lives in RequiredVsAssignedChart alongside this one.
 */
export function DemandCapacityChart({ points }: { points: HourlyDemandCapacityPointView[] }) {
  const total = points.reduce((sum, p) => sum + p.requiredCount + p.assignedCount, 0);
  if (total === 0) {
    return <NoDataNote reason="no requirements/allocations recorded for this terminal/date" />;
  }

  const data = points.map((p) => ({
    hour: new Date(p.hourStart).toLocaleTimeString([], { hour: "2-digit", hour12: false }),
    required: p.requiredCount,
    assigned: p.assignedCount,
  }));

  return (
    <ResponsiveContainer width="100%" height={240}>
      <LineChart data={data} aria-label="Demand vs. capacity by hour">
        <CartesianGrid strokeDasharray="3 3" className="stroke-border" />
        <XAxis dataKey="hour" tick={{ fontSize: 11 }} interval={2} />
        <YAxis tick={{ fontSize: 11 }} allowDecimals={false} />
        <Tooltip />
        <Legend wrapperStyle={{ fontSize: 12 }} />
        <Line type="monotone" dataKey="required" name="Required" stroke="var(--color-ink-faint)" strokeWidth={2} dot={false} />
        <Line type="monotone" dataKey="assigned" name="Assigned" stroke="var(--color-accent)" strokeWidth={2} dot={false} />
      </LineChart>
    </ResponsiveContainer>
  );
}
