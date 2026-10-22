import { Cell, Pie, PieChart, ResponsiveContainer, Tooltip } from "recharts";
import { useMemo } from "react";
import type { TurnaroundView } from "../../types";
import { NoDataNote } from "../QueryState";

export function TaskCompletionChart({ turnarounds }: { turnarounds: TurnaroundView[] }) {
  const data = useMemo(() => {
    let pending = 0;
    let complete = 0;
    for (const t of turnarounds) {
      for (const task of t.tasks) {
        if (task.status === "COMPLETE") complete += 1;
        else pending += 1;
      }
    }
    return [
      { name: "Complete", value: complete, color: "var(--color-success)" },
      { name: "Pending", value: pending, color: "var(--color-warning)" },
    ];
  }, [turnarounds]);

  const total = data.reduce((sum, d) => sum + d.value, 0);
  if (total === 0) return <NoDataNote reason="no active turnarounds with tasks yet" />;

  return (
    <ResponsiveContainer width="100%" height={220}>
      <PieChart aria-label="Turnaround task completion status">
        <Pie data={data} dataKey="value" nameKey="name" cx="50%" cy="50%" innerRadius={40} outerRadius={80} label={{ fontSize: 11 }}>
          {data.map((entry) => (
            <Cell key={entry.name} fill={entry.color} />
          ))}
        </Pie>
        <Tooltip />
      </PieChart>
    </ResponsiveContainer>
  );
}
