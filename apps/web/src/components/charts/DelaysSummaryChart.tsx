import { Bar, BarChart, Cell, LabelList, ResponsiveContainer, XAxis, YAxis } from "recharts";
import type { FlightOpsDelayDistribution } from "../../types";
import { NoDataNote } from "../QueryState";

/** Compact 3-bucket summary of the dashboard's own actual-delay distribution — merges its
 * 5 canonical buckets (FlightOpsMetricsService's 15/30/60-minute boundaries, already
 * unit-tested and documented) into on-time/minor/major rather than inventing a different
 * set of boundaries. */
export function DelaysSummaryChart({ distribution }: { distribution: FlightOpsDelayDistribution }) {
  const data = [
    {
      bucket: "On time",
      sub: "< 15 min",
      count: distribution.earlyOrOnSchedule + distribution.oneTo14,
      color: "var(--color-success)",
    },
    {
      bucket: "Minor delay",
      sub: "15–59 min",
      count: distribution.fifteenTo29 + distribution.thirtyTo59,
      color: "var(--color-warning)",
    },
    { bucket: "Major delay", sub: "60+ min", count: distribution.sixtyPlus, color: "var(--color-critical)" },
  ];
  const total = data.reduce((sum, d) => sum + d.count, 0);

  if (total === 0 && distribution.missing === 0) {
    return <NoDataNote reason="no flights with a recorded delay in this range" />;
  }

  return (
    <div>
      <ResponsiveContainer width="100%" height={180}>
        <BarChart data={data} aria-label="Delay summary">
          <XAxis dataKey="bucket" tick={{ fontSize: 11 }} tickLine={false} axisLine={false} />
          <YAxis hide allowDecimals={false} />
          <Bar dataKey="count" radius={[6, 6, 0, 0]} maxBarSize={70}>
            <LabelList dataKey="count" position="top" style={{ fontSize: 13, fontWeight: 600, fill: "currentColor" }} />
            {data.map((d) => (
              <Cell key={d.bucket} fill={d.color} />
            ))}
          </Bar>
        </BarChart>
      </ResponsiveContainer>
      <div className="mt-1 grid grid-cols-3 text-center text-xs text-ink-faint">
        {data.map((d) => (
          <span key={d.bucket}>{d.sub}</span>
        ))}
      </div>
      <p className="mt-1 text-xs text-ink-faint">
        {distribution.missing} flight{distribution.missing === 1 ? "" : "s"} excluded — no valid scheduled+actual time
        pair.
      </p>
    </div>
  );
}
