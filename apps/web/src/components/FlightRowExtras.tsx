import { RiskBadge } from "./StatusBadges";
import type { RiskView, TurnaroundView } from "../types";

/**
 * Pure presentational cells — the caller fetches risk/turnaround data once for the whole
 * visible set via useFleetRisks/useFleetTurnarounds (one batch request each) and passes
 * each row's own entry down, rather than every row fetching its own flight's data.
 */
export function RiskCell({ risk, isLoading }: { risk: RiskView | undefined; isLoading: boolean }) {
  if (isLoading || !risk) return <span className="text-xs text-ink-faint">—</span>;
  return <RiskBadge level={risk.level} lowConfidence={risk.lowConfidence} />;
}

export function TurnaroundProgressCell({ turnaround }: { turnaround: TurnaroundView | undefined }) {
  if (!turnaround) return <span className="text-xs text-ink-faint">Not started</span>;

  const total = turnaround.tasks.length;
  const done = turnaround.tasks.filter((t) => t.status === "COMPLETE").length;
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
