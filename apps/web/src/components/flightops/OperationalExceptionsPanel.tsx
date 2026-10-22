import { AlertTriangle, Ban, Clock, Route } from "lucide-react";
import type { FlightOpsExceptionEntry, FlightOpsExceptionSeverity } from "../../types";
import { Badge, type BadgeTone } from "../Badge";
import { EmptyState } from "../QueryState";

const SEVERITY_META: Record<FlightOpsExceptionSeverity, { tone: BadgeTone; icon: JSX.Element; label: string }> = {
  CRITICAL: { tone: "critical", icon: <AlertTriangle size={12} />, label: "Critical delay" },
  WARNING: { tone: "warning", icon: <Clock size={12} />, label: "Delayed" },
  CANCELLED: { tone: "critical", icon: <Ban size={12} />, label: "Cancelled" },
  DIVERTED: { tone: "critical", icon: <Route size={12} />, label: "Diverted" },
  STALE: { tone: "warning", icon: <Clock size={12} />, label: "Stale data" },
  MISSING_TIME: { tone: "neutral", icon: <Clock size={12} />, label: "Missing time" },
};

function delayLabel(minutes: number | null): string {
  if (minutes == null) return "—";
  if (minutes < 0) return `Early by ${Math.abs(minutes)} min`;
  return `${minutes} min late`;
}

/** The most significant delays, cancellations, diversions, and missing/stale-data issues
 * — never a fabricated cause: `reason` only ever names a specific missing-data condition
 * this backend can actually observe (per FlightOpsMetricsService), never an invented
 * cause like "weather" or "crew." */
export function OperationalExceptionsPanel({
  exceptions,
  onSelect,
}: {
  exceptions: FlightOpsExceptionEntry[];
  onSelect?: (flightId: string) => void;
}) {
  if (exceptions.length === 0) {
    return <EmptyState message="No operational exceptions — nothing cancelled, significantly delayed, or stale right now." />;
  }

  return (
    <ul className="space-y-2">
      {exceptions.map((entry) => {
        const meta = SEVERITY_META[entry.severity];
        const delay = entry.actualDelayMinutes ?? entry.expectedDelayMinutes;
        const delayIsEstimate = entry.actualDelayMinutes == null && entry.expectedDelayMinutes != null;
        return (
          <li
            key={entry.flightId}
            className="flex items-center justify-between gap-3 rounded-lg border border-border bg-surface-raised p-3 text-sm shadow-card dark:shadow-card-dark"
          >
            <div className="min-w-0">
              <button
                onClick={() => onSelect?.(entry.flightId)}
                className="font-medium text-accent hover:underline"
              >
                {entry.carrier}
                {entry.flightNumber}
              </button>
              <span className="ml-2 text-ink-muted">
                {entry.origin} → {entry.destination}
              </span>
              {entry.reason && <p className="mt-0.5 text-xs text-ink-faint">{entry.reason}</p>}
            </div>
            <div className="flex items-center gap-3 whitespace-nowrap text-xs text-ink-faint">
              {delay != null && (
                <span className={delay >= 15 ? "font-medium text-critical" : "text-ink-muted"}>
                  {delayLabel(delay)}
                  {delayIsEstimate && " (expected)"}
                </span>
              )}
              <span>{entry.sourceSystem}</span>
              <Badge tone={meta.tone} icon={meta.icon}>
                {meta.label}
              </Badge>
            </div>
          </li>
        );
      })}
    </ul>
  );
}
