import { Bar, BarChart, CartesianGrid, Legend, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import type { WorkAreaMetricsView } from "../../types";
import { NoDataNote } from "../QueryState";

/** Required vs. assigned staffing by work area/role, fed from the backend's own
 * AllocationMetricsService — never computed client-side, so this always agrees with the
 * Aircraft Resource Board's own per-work-area rows. Each row keeps its own unit/role label
 * rather than being summed into a single undifferentiated count (spec §7). */
export function RequiredVsAssignedChart({ metrics, labelFor }: {
  metrics: WorkAreaMetricsView[];
  labelFor: (workAreaInstanceId: string) => string;
}) {
  if (metrics.length === 0) {
    return <NoDataNote reason="no requirements generated yet for the visits in this terminal/date" />;
  }

  const data = metrics.map((m) => ({
    label: `${labelFor(m.workAreaInstanceId)} / ${m.roleOrType}`,
    required: m.required,
    assigned: m.assigned,
  }));

  return (
    <ResponsiveContainer width="100%" height={Math.max(160, data.length * 36)}>
      <BarChart data={data} layout="vertical" margin={{ left: 16 }} aria-label="Required vs. assigned by work area">
        <CartesianGrid strokeDasharray="3 3" className="stroke-border" />
        <XAxis type="number" allowDecimals={false} tick={{ fontSize: 11 }} />
        <YAxis type="category" dataKey="label" tick={{ fontSize: 11 }} width={160} />
        <Tooltip />
        <Legend wrapperStyle={{ fontSize: 12 }} />
        <Bar dataKey="required" name="Required" fill="var(--color-ink-faint)" radius={[0, 3, 3, 0]} />
        <Bar dataKey="assigned" name="Assigned" fill="var(--color-accent)" radius={[0, 3, 3, 0]} />
      </BarChart>
    </ResponsiveContainer>
  );
}
