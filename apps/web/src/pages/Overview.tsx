import { useMemo } from "react";
import { useQuery } from "@tanstack/react-query";
import { fetchFlights, fetchIncidents, fetchStandBoard, fetchStands } from "../api";
import { useFleetRisks, useFleetTurnarounds } from "../hooks/useFleetDerivedData";
import { KpiCard } from "../components/KpiCard";
import { StandDiagram } from "../components/StandDiagram";
import { ArrivalsDeparturesChart } from "../components/charts/ArrivalsDeparturesChart";
import { TurnaroundDurationChart } from "../components/charts/TurnaroundDurationChart";
import { DelayReasonsChart } from "../components/charts/DelayReasonsChart";
import { TaskCompletionChart } from "../components/charts/TaskCompletionChart";
import { IncidentStatusBadge } from "../components/StatusBadges";
import { ErrorState, LoadingState, EmptyState } from "../components/QueryState";
import { useTimeDisplay } from "../timeDisplay";

function todayIsoDate(): string {
  return new Date().toISOString().slice(0, 10);
}

function ageLabel(openedAt: string): string {
  const minutes = Math.max(0, Math.round((Date.now() - new Date(openedAt).getTime()) / 60_000));
  if (minutes < 60) return `${minutes}m`;
  return `${Math.floor(minutes / 60)}h ${minutes % 60}m`;
}

export default function Overview() {
  const today = todayIsoDate();
  const { formatDateTime } = useTimeDisplay();

  const flightsQuery = useQuery({ queryKey: ["flights"], queryFn: fetchFlights });
  const incidentsQuery = useQuery({ queryKey: ["incidents"], queryFn: fetchIncidents });
  const standsQuery = useQuery({ queryKey: ["stands"], queryFn: fetchStands });
  const boardQuery = useQuery({ queryKey: ["stands", "board", today], queryFn: () => fetchStandBoard(today) });

  const flights = flightsQuery.data ?? [];
  const { risks } = useFleetRisks(flights);
  const { turnarounds } = useFleetTurnarounds(flights);

  const departed = flights.filter((f) => f.actualOffBlock);
  const onTimeDepartures = departed.filter((f) => {
    if (!f.scheduledOffBlock) return false;
    const delayMinutes = (new Date(f.actualOffBlock!).getTime() - new Date(f.scheduledOffBlock).getTime()) / 60_000;
    return delayMinutes <= 15;
  });
  const activeTurnarounds = flights.filter((f) => f.lifecycle === "TURNAROUND");
  const riskWarnings = risks.filter((r) => r.level !== "LOW");
  const occupiedStands = (boardQuery.data ?? []).filter((a) => a.status === "ACTIVE");
  const openIncidents = (incidentsQuery.data ?? []).filter((i) => i.status !== "RESOLVED");

  const topIncidents = useMemo(
    () => [...openIncidents].sort((a, b) => new Date(a.openedAt).getTime() - new Date(b.openedAt).getTime()).slice(0, 6),
    [openIncidents]
  );

  if (flightsQuery.isLoading) return <LoadingState label="Loading operations overview…" />;
  if (flightsQuery.error) return <ErrorState message={`Could not load flights: ${(flightsQuery.error as Error).message}`} />;

  return (
    <section className="space-y-6">
      <h1 className="text-xl font-semibold text-ink">Operations Overview</h1>

      <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-6">
        <KpiCard
          label="Arrivals/Departures"
          value={flights.length}
          definition="Total flights with a scheduled on- or off-block time today."
          window="Today"
          drilldownTo="/flights"
        />
        <KpiCard
          label="On-time departures"
          value={departed.length === 0 ? "—" : `${Math.round((onTimeDepartures.length / departed.length) * 100)}%`}
          definition="Departures within 15 min of scheduled off-block, divided by departures with a recorded actual off-block time (not all flights)."
          window="Today"
          drilldownTo="/flights"
        />
        <KpiCard
          label="Active turnarounds"
          value={activeTurnarounds.length}
          definition="Flights currently in the TURNAROUND lifecycle state."
          window="Now"
          drilldownTo="/turnarounds"
        />
        <KpiCard
          label="Risk warnings"
          value={riskWarnings.length}
          definition="Flights with a MEDIUM or HIGH rule-based delay-risk assessment (advisory only)."
          window="Now"
          tone={riskWarnings.length > 0 ? "warning" : "neutral"}
          drilldownTo="/flights"
        />
        <KpiCard
          label="Occupied stands"
          value={occupiedStands.length}
          definition="Stands with an ACTIVE assignment for the selected date."
          window="Today"
          drilldownTo="/stands"
        />
        <KpiCard
          label="Open incidents"
          value={openIncidents.length}
          definition="Incidents not yet RESOLVED. This system does not record incident severity, so this is a count only, not a 'critical' tier."
          window="Now"
          tone={openIncidents.length > 0 ? "warning" : "neutral"}
          drilldownTo="/incidents"
        />
      </div>

      <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
        <h2 className="mb-3 text-sm font-semibold text-ink">Apron / stand occupancy</h2>
        {standsQuery.isLoading ? (
          <LoadingState label="Loading stands…" />
        ) : (
          <StandDiagram stands={standsQuery.data ?? []} assignments={boardQuery.data ?? []} flights={flights} />
        )}
      </div>

      <div className="grid gap-4 lg:grid-cols-2">
        <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
          <h2 className="mb-2 text-sm font-semibold text-ink">Arrivals & departures by hour</h2>
          <ArrivalsDeparturesChart flights={flights} />
        </div>
        <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
          <h2 className="mb-2 text-sm font-semibold text-ink">Turnaround duration distribution</h2>
          <TurnaroundDurationChart flights={flights} />
        </div>
        <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
          <h2 className="mb-2 text-sm font-semibold text-ink">Delay reasons</h2>
          <DelayReasonsChart risks={risks} />
        </div>
        <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
          <h2 className="mb-2 text-sm font-semibold text-ink">Task completion status</h2>
          <TaskCompletionChart turnarounds={turnarounds} />
        </div>
      </div>

      <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
        <h2 className="mb-3 text-sm font-semibold text-ink">Exceptions</h2>
        {topIncidents.length === 0 ? (
          <EmptyState message="No open incidents." />
        ) : (
          <ul className="space-y-2">
            {topIncidents.map((incident) => (
              <li key={incident.id} className="flex items-center justify-between gap-3 rounded-lg border border-border p-2 text-sm">
                <div className="min-w-0">
                  <span className="font-medium text-ink">{incident.category}</span>
                  <span className="ml-2 truncate text-ink-muted">{incident.description}</span>
                </div>
                <div className="flex items-center gap-3 whitespace-nowrap text-xs text-ink-faint">
                  <span>{incident.owner ?? "unassigned"}</span>
                  <span>{ageLabel(incident.openedAt)}</span>
                  <span>{formatDateTime(incident.openedAt)}</span>
                  <IncidentStatusBadge status={incident.status} />
                </div>
              </li>
            ))}
          </ul>
        )}
      </div>
    </section>
  );
}
