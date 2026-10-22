import { useState } from "react";
import { Bar, BarChart, CartesianGrid, Cell, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import type { FlightOpsDelayDistribution } from "../../types";
import { NoDataNote } from "../QueryState";

const BUCKET_META: { key: keyof FlightOpsDelayDistribution; label: string; color: string }[] = [
  { key: "earlyOrOnSchedule", label: "Early / on sched.", color: "var(--color-success)" },
  { key: "oneTo14", label: "1–14 min", color: "var(--color-accent)" },
  { key: "fifteenTo29", label: "15–29 min", color: "var(--color-warning)" },
  { key: "thirtyTo59", label: "30–59 min", color: "var(--color-critical)" },
  { key: "sixtyPlus", label: "60+ min", color: "#7f1d1d" },
];

/** Actual vs. expected (forecast) delay distribution are two deliberately separate chart
 * views, never merged — per the request's explicit "keep actual and forecast delay views
 * separate" instruction. The missing-data count is shown as a footnote outside the five
 * buckets, never silently dropped. */
export function DelayDistributionChart({
  actual,
  expected,
}: {
  actual: FlightOpsDelayDistribution;
  expected: FlightOpsDelayDistribution;
}) {
  const [mode, setMode] = useState<"actual" | "expected">("actual");
  const distribution = mode === "actual" ? actual : expected;

  const data = BUCKET_META.map((b) => ({ bucket: b.label, count: distribution[b.key], color: b.color }));
  const total = data.reduce((sum, d) => sum + d.count, 0);

  if (total === 0 && distribution.missing === 0) {
    return <NoDataNote reason="no flights with a recorded delay in this range" />;
  }

  return (
    <div>
      <div className="mb-2 flex justify-end gap-1 text-xs">
        {(["actual", "expected"] as const).map((m) => (
          <button
            key={m}
            onClick={() => setMode(m)}
            className={`rounded-full px-2 py-0.5 ${
              mode === m ? "bg-accent-soft text-accent-strong" : "text-ink-faint hover:bg-surface-sunken"
            }`}
          >
            {m === "actual" ? "Actual delay" : "Expected (forecast) delay"}
          </button>
        ))}
      </div>
      <ResponsiveContainer width="100%" height={200}>
        <BarChart data={data} layout="vertical" aria-label={`${mode} delay distribution`}>
          <CartesianGrid strokeDasharray="3 3" className="stroke-border" />
          <XAxis type="number" tick={{ fontSize: 11 }} allowDecimals={false} />
          <YAxis type="category" dataKey="bucket" tick={{ fontSize: 11 }} width={100} />
          <Tooltip />
          <Bar dataKey="count" radius={[0, 3, 3, 0]}>
            {data.map((d) => (
              <Cell key={d.bucket} fill={d.color} />
            ))}
          </Bar>
        </BarChart>
      </ResponsiveContainer>
      <p className="mt-1 text-xs text-ink-faint">
        {distribution.missing} flight{distribution.missing === 1 ? "" : "s"} excluded — no valid scheduled+
        {mode === "actual" ? "actual" : "estimated"} time pair.
      </p>
    </div>
  );
}
