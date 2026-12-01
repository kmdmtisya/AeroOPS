import { useState } from "react";
import { Link } from "react-router-dom";
import { useQuery } from "@tanstack/react-query";
import { ChevronRight } from "lucide-react";
import { fetchTerminalResourceSummary } from "../../api";
import type { FlightView, WorkAreaInstanceView } from "../../types";
import { LoadingState, ErrorState, EmptyState } from "../QueryState";
import { Badge } from "../Badge";

/**
 * One terminal's work-area tile: a compact coverage summary plus a dropdown of the work
 * areas enabled at that terminal. Selecting one drills down to the specific aircraft
 * currently required/assigned/actual in that work area, each linking to its full visit
 * detail (the "specific tasks" — requirements/allocations — live there, not duplicated
 * here). Self-fetching, like FlightDetailDrawer's own per-instance query, since each tile
 * genuinely needs its own terminal-scoped summary rather than slicing one shared fetch.
 */
export function TerminalWorkAreaTile({
  terminal,
  date,
  workAreas,
  flightsById,
}: {
  terminal: string;
  date: string;
  workAreas: WorkAreaInstanceView[];
  flightsById: Map<string, FlightView>;
}) {
  const summaryQuery = useQuery({
    queryKey: ["terminal-resource-summary", terminal, date],
    queryFn: () => fetchTerminalResourceSummary(terminal, date),
    refetchInterval: 30_000,
  });
  const [selectedWorkAreaId, setSelectedWorkAreaId] = useState("");

  const totalShortfall = summaryQuery.data?.byWorkArea.reduce((sum, m) => sum + m.shortfall, 0) ?? 0;
  const atRiskCount = summaryQuery.data?.atRiskVisits.length ?? 0;
  const entries = selectedWorkAreaId ? summaryQuery.data?.visitsByWorkArea[selectedWorkAreaId] ?? [] : [];

  return (
    <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
      <div className="mb-2 flex items-center justify-between">
        <h3 className="text-base font-semibold text-ink">{terminal}</h3>
        {summaryQuery.data && (
          <span className="flex gap-1.5">
            {totalShortfall > 0 && <Badge tone="critical">Shortfall {totalShortfall}</Badge>}
            {atRiskCount > 0 && <Badge tone="warning">{atRiskCount} need attention</Badge>}
            {totalShortfall === 0 && atRiskCount === 0 && <Badge tone="success">On track</Badge>}
          </span>
        )}
      </div>

      {summaryQuery.isLoading && <LoadingState label="Loading…" />}
      {summaryQuery.error && (
        <ErrorState message={`Could not load summary: ${(summaryQuery.error as Error).message}`} />
      )}

      {summaryQuery.data && (
        <>
          <label className="mb-1 block text-xs text-ink-faint" htmlFor={`work-area-${terminal}`}>
            Work area
          </label>
          <select
            id={`work-area-${terminal}`}
            className="w-full rounded-lg border border-border bg-surface px-2 py-1.5 text-sm"
            value={selectedWorkAreaId}
            onChange={(e) => setSelectedWorkAreaId(e.target.value)}
          >
            <option value="">Select a work area to drill down…</option>
            {workAreas.map((wa) => {
              const metrics = summaryQuery.data!.byWorkArea.filter((m) => m.workAreaInstanceId === wa.id);
              const shortfall = metrics.reduce((sum, m) => sum + m.shortfall, 0);
              return (
                <option key={wa.id} value={wa.id}>
                  {wa.displayLabel}
                  {shortfall > 0 ? ` (shortfall ${shortfall})` : ""}
                </option>
              );
            })}
          </select>

          {selectedWorkAreaId && (
            <div className="mt-2 border-t border-border pt-2">
              {entries.length === 0 ? (
                <EmptyState message="No aircraft currently require this work area for this date." />
              ) : (
                <ul className="space-y-1 text-sm">
                  {entries.map((entry) => {
                    const flight = flightsById.get(entry.flightLegId);
                    return (
                      <li key={`${entry.visitId}-${entry.roleOrType}`}>
                        <Link
                          to={`/resources/visits/${entry.flightLegId}`}
                          className="flex items-center justify-between rounded-lg px-1.5 py-1 hover:bg-surface-sunken"
                        >
                          <span className="flex items-center gap-1 text-accent-strong">
                            {flight ? `${flight.carrier}${flight.flightNumber}` : entry.flightLegId}
                            <ChevronRight size={14} className="text-ink-faint" />
                          </span>
                          <span className="text-xs text-ink-faint">
                            {entry.roleOrType}: {entry.assigned}/{entry.required} assigned
                            {entry.shortfall > 0 && (
                              <span className="ml-1 text-critical">(short {entry.shortfall})</span>
                            )}
                          </span>
                        </Link>
                      </li>
                    );
                  })}
                </ul>
              )}
            </div>
          )}
        </>
      )}
    </div>
  );
}
