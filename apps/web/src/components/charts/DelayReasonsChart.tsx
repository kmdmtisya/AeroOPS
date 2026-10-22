import { Cell, Pie, PieChart, ResponsiveContainer, Tooltip } from "recharts";
import { useMemo } from "react";
import type { RiskView } from "../../types";
import { NoDataNote } from "../QueryState";

const COLORS = ["var(--color-accent)", "var(--color-warning)", "var(--color-critical)", "var(--color-success)", "var(--color-ink-faint)"];

/** Aggregates RiskReason.field across every fetched risk assessment that has
 * contributing reasons — a flight with an empty reasons[] (no risk factors) is
 * excluded, not counted as a "no reason" bucket. */
export function DelayReasonsChart({ risks }: { risks: RiskView[] }) {
  const data = useMemo(() => {
    const counts = new Map<string, number>();
    for (const risk of risks) {
      for (const reason of risk.reasons) {
        counts.set(reason.field, (counts.get(reason.field) ?? 0) + 1);
      }
    }
    return Array.from(counts.entries()).map(([field, count]) => ({ field, count }));
  }, [risks]);

  if (data.length === 0) return <NoDataNote reason="no flights currently have a contributing risk reason" />;

  return (
    <ResponsiveContainer width="100%" height={220}>
      <PieChart aria-label="Delay reasons by contributing field">
        <Pie data={data} dataKey="count" nameKey="field" cx="50%" cy="50%" outerRadius={80} label={{ fontSize: 11 }}>
          {data.map((entry, index) => (
            <Cell key={entry.field} fill={COLORS[index % COLORS.length]} />
          ))}
        </Pie>
        <Tooltip />
      </PieChart>
    </ResponsiveContainer>
  );
}
