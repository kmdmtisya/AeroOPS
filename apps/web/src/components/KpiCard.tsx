import { Info, TrendingDown, TrendingUp } from "lucide-react";
import { Link } from "react-router-dom";
import type { ReactNode } from "react";

interface KpiCardProps {
  label: string;
  value: ReactNode;
  definition: string;
  window: string;
  drilldownTo?: string;
  /** Only rendered when a real comparison point exists — never fabricate a trend. */
  trend?: { direction: "up" | "down"; label: string } | null;
  tone?: "neutral" | "warning" | "critical";
}

const TONE_RING: Record<NonNullable<KpiCardProps["tone"]>, string> = {
  neutral: "",
  warning: "ring-1 ring-warning/40",
  critical: "ring-1 ring-critical/40",
};

export function KpiCard({ label, value, definition, window, drilldownTo, trend, tone = "neutral" }: KpiCardProps) {
  const content = (
    <div
      className={`group relative flex h-full flex-col gap-2 rounded-xl border border-border bg-surface-raised p-4 shadow-card transition-shadow motion-reduce:transition-none dark:shadow-card-dark hover:shadow-md ${TONE_RING[tone]}`}
    >
      <div className="flex items-center justify-between">
        <span className="text-sm font-medium text-ink-muted">{label}</span>
        <span className="relative inline-flex" title={`${definition} — window: ${window}`}>
          <Info size={14} className="text-ink-faint" aria-hidden />
          <span className="sr-only">{definition}</span>
        </span>
      </div>
      <div className="text-3xl font-semibold tracking-tight text-ink">{value}</div>
      <div className="flex items-center justify-between text-xs text-ink-faint">
        <span>{window}</span>
        {trend && (
          <span
            className={`inline-flex items-center gap-0.5 ${trend.direction === "up" ? "text-success" : "text-critical"}`}
          >
            {trend.direction === "up" ? <TrendingUp size={12} /> : <TrendingDown size={12} />}
            {trend.label}
          </span>
        )}
      </div>
    </div>
  );

  if (!drilldownTo) return content;

  return (
    <Link to={drilldownTo} className="block focus:outline-none focus:ring-2 focus:ring-accent rounded-xl">
      {content}
    </Link>
  );
}
