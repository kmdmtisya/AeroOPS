import { useState } from "react";
import { Link } from "react-router-dom";
import { useQuery } from "@tanstack/react-query";
import { BarChart3 } from "lucide-react";
import { fetchFlights, fetchTerminalResourceSummary, fetchWorkAreaInstances } from "../api";
import { LoadingState, ErrorState, EmptyState } from "../components/QueryState";
import { Badge } from "../components/Badge";
import { RequiredVsAssignedChart } from "../components/charts/RequiredVsAssignedChart";
import { DemandCapacityChart } from "../components/charts/DemandCapacityChart";
import { TerminalWorkAreaTile } from "../components/flightops/TerminalWorkAreaTile";

function todayIso(): string {
  return new Date().toISOString().slice(0, 10);
}

/**
 * Terminal Resource Dashboard (spec §8). The heatmap and allocation-Gantt chart described in
 * the original spec were deprioritized in this pass in favor of shipping a working, tested
 * core end to end — see docs/AEROOPS_EXECUTION_PLAN_PHASE10.md's open items for the explicit
 * backlog note. The per-terminal tile grid (one tile per terminal, each with a work-area
 * dropdown drilling down to the specific aircraft/tasks in that work area) is the primary
 * at-a-glance view; the charts below it support deeper analysis of one terminal at a time.
 */
export default function TerminalResourceDashboard() {
  const instancesQuery = useQuery({ queryKey: ["workareas", "instances"], queryFn: fetchWorkAreaInstances });
  const flightsQuery = useQuery({ queryKey: ["flights"], queryFn: fetchFlights });

  const terminals = Array.from(
    new Set((instancesQuery.data ?? []).filter((i) => i.scope === "TERMINAL" && i.terminal).map((i) => i.terminal as string)),
  ).sort();

  const [date, setDate] = useState(todayIso());
  const [detailTerminal, setDetailTerminal] = useState("");
  const effectiveDetailTerminal = detailTerminal || terminals[0] || "";

  const instancesById = new Map((instancesQuery.data ?? []).map((i) => [i.id, i]));
  const flightsById = new Map((flightsQuery.data ?? []).map((f) => [f.id, f]));

  const detailSummaryQuery = useQuery({
    queryKey: ["terminal-resource-summary", effectiveDetailTerminal, date],
    queryFn: () => fetchTerminalResourceSummary(effectiveDetailTerminal, date),
    enabled: !!effectiveDetailTerminal,
    refetchInterval: 30_000,
  });

  if (instancesQuery.isLoading) return <LoadingState label="Loading terminal resource dashboard…" />;
  if (instancesQuery.error) {
    return <ErrorState message={`Could not load work areas: ${(instancesQuery.error as Error).message}`} />;
  }
  if (terminals.length === 0) {
    return (
      <EmptyState message="No terminal-scoped work areas are configured yet. Enable one from Work Area Configuration first." />
    );
  }

  return (
    <section className="space-y-4">
      <h1 className="flex items-center gap-2 text-xl font-semibold text-ink">
        <BarChart3 size={20} /> Terminal Resource Dashboard
      </h1>

      <div className="flex flex-wrap items-center gap-2">
        <label className="text-sm text-ink-muted" htmlFor="terminal-dashboard-date">Date</label>
        <input
          id="terminal-dashboard-date"
          type="date"
          className="rounded-lg border border-border bg-surface-raised px-2 py-1.5 text-sm"
          value={date}
          onChange={(e) => setDate(e.target.value)}
        />
      </div>

      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {terminals.map((t) => (
          <TerminalWorkAreaTile
            key={t}
            terminal={t}
            date={date}
            workAreas={(instancesQuery.data ?? []).filter((i) => i.scope === "TERMINAL" && i.terminal === t && i.active)}
            flightsById={flightsById}
          />
        ))}
      </div>

      <div className="flex flex-wrap items-center gap-2 border-t border-border pt-4">
        <h2 className="text-sm font-semibold text-ink">Detailed view</h2>
        <select
          className="rounded-lg border border-border bg-surface-raised px-2 py-1.5 text-sm"
          value={effectiveDetailTerminal}
          onChange={(e) => setDetailTerminal(e.target.value)}
        >
          {terminals.map((t) => (
            <option key={t} value={t}>{t}</option>
          ))}
        </select>
      </div>

      {detailSummaryQuery.isLoading && <LoadingState label="Loading summary…" />}
      {detailSummaryQuery.error && (
        <ErrorState message={`Could not load summary: ${(detailSummaryQuery.error as Error).message}`} />
      )}

      {detailSummaryQuery.data && (
        <>
          <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
            <h2 className="mb-2 text-sm font-semibold text-ink">Required vs. assigned by work area</h2>
            <RequiredVsAssignedChart
              metrics={detailSummaryQuery.data.byWorkArea}
              labelFor={(id) => instancesById.get(id)?.displayLabel ?? id}
            />
          </div>

          <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
            <h2 className="mb-2 text-sm font-semibold text-ink">Demand vs. capacity by hour</h2>
            <DemandCapacityChart points={detailSummaryQuery.data.hourlySeries} />
          </div>

          <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
            <h2 className="mb-2 text-sm font-semibold text-ink">Visits needing intervention</h2>
            {detailSummaryQuery.data.atRiskVisits.length === 0 ? (
              <EmptyState message="No shortfalls or impact-review flags for this terminal/date." />
            ) : (
              <ul className="space-y-1 text-sm">
                {detailSummaryQuery.data.atRiskVisits.map((v) => {
                  const flight = flightsById.get(v.flightLegId);
                  return (
                    <li key={v.visitId} className="flex items-center justify-between border-b border-border/50 py-1">
                      <Link to={`/resources/visits/${v.flightLegId}`} className="text-accent-strong hover:underline">
                        {flight ? `${flight.carrier}${flight.flightNumber}` : v.flightLegId}
                      </Link>
                      <span className="flex gap-2">
                        {v.needsImpactReview && <Badge tone="warning">Impact review</Badge>}
                        {v.totalShortfall > 0 && <Badge tone="critical">Shortfall {v.totalShortfall}</Badge>}
                      </span>
                    </li>
                  );
                })}
              </ul>
            )}
          </div>

          <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
            <h2 className="mb-2 text-sm font-semibold text-ink">Named equipment (by type)</h2>
            {Object.keys(detailSummaryQuery.data.namedEquipmentUnitsByType).length === 0 ? (
              <EmptyState message="No named equipment deployment recorded for this terminal/date." />
            ) : (
              <ul className="text-sm text-ink">
                {Object.entries(detailSummaryQuery.data.namedEquipmentUnitsByType).map(([type, n]) => (
                  <li key={type}>{type}: {n}</li>
                ))}
              </ul>
            )}
          </div>
        </>
      )}
    </section>
  );
}
