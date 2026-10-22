import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { fetchFlights, fetchIncidents, fetchStandBoard, fetchStands } from "../api";
import { useFleetTurnarounds } from "../hooks/useFleetDerivedData";
import { isStale } from "../format";
import { useTimeDisplay } from "../timeDisplay";
import { ErrorState, LoadingState } from "../components/QueryState";

function todayIsoDate(): string {
  return new Date().toISOString().slice(0, 10);
}

function MetricRow({
  label,
  value,
  definition,
  denominator,
}: {
  label: string;
  value: string;
  definition: string;
  denominator: string;
}) {
  return (
    <div className="flex flex-col gap-1 border-b border-border py-3 last:border-0">
      <div className="flex items-baseline justify-between">
        <span className="font-medium text-ink">{label}</span>
        <span className="text-lg font-semibold text-ink">{value}</span>
      </div>
      <p className="text-xs text-ink-faint">{definition}</p>
      <p className="text-xs text-ink-faint">Denominator: {denominator}</p>
    </div>
  );
}

export default function Analytics() {
  const [date] = useState(todayIsoDate());
  const { activeZoneLabel } = useTimeDisplay();

  const flightsQuery = useQuery({ queryKey: ["flights"], queryFn: fetchFlights });
  const incidentsQuery = useQuery({ queryKey: ["incidents"], queryFn: fetchIncidents });
  const standsQuery = useQuery({ queryKey: ["stands"], queryFn: fetchStands });
  const boardQuery = useQuery({ queryKey: ["stands", "board", date], queryFn: () => fetchStandBoard(date) });

  const flights = flightsQuery.data ?? [];
  const { turnarounds } = useFleetTurnarounds(flights);

  if (flightsQuery.isLoading) return <LoadingState label="Loading analytics…" />;
  if (flightsQuery.error) return <ErrorState message={`Could not load flights: ${(flightsQuery.error as Error).message}`} />;

  const departed = flights.filter((f) => f.actualOffBlock);
  const onTime = departed.filter((f) => {
    if (!f.scheduledOffBlock) return false;
    return (new Date(f.actualOffBlock!).getTime() - new Date(f.scheduledOffBlock).getTime()) / 60_000 <= 15;
  });

  const completedTurnarounds = flights.filter((f) => f.actualOnBlock && f.actualOffBlock);
  const avgTurnaroundMinutes =
    completedTurnarounds.length === 0
      ? null
      : completedTurnarounds.reduce(
          (sum, f) => sum + (new Date(f.actualOffBlock!).getTime() - new Date(f.actualOnBlock!).getTime()) / 60_000,
          0
        ) / completedTurnarounds.length;

  let expectedTasks = 0;
  let completedTasks = 0;
  for (const t of turnarounds) {
    expectedTasks += t.tasks.length;
    completedTasks += t.tasks.filter((task) => task.status === "COMPLETE").length;
  }

  const occupiedWindow = (boardQuery.data ?? []).filter((a) => a.status === "ACTIVE");
  const totalStandMinutes = (standsQuery.data?.length ?? 0) * 24 * 60;
  const occupiedMinutes = occupiedWindow.reduce(
    (sum, a) => sum + (new Date(a.windowEnd).getTime() - new Date(a.windowStart).getTime()) / 60_000,
    0
  );

  const resolvedIncidents = (incidentsQuery.data ?? []).filter((i) => i.status === "RESOLVED" && i.resolvedAt);
  const avgResolutionMinutes =
    resolvedIncidents.length === 0
      ? null
      : resolvedIncidents.reduce(
          (sum, i) => sum + (new Date(i.resolvedAt!).getTime() - new Date(i.openedAt).getTime()) / 60_000,
          0
        ) / resolvedIncidents.length;

  const staleCount = flights.filter((f) => isStale(f.updatedAt)).length;

  return (
    <section>
      <h1 className="mb-1 text-xl font-semibold text-ink">Analytics & Reports</h1>
      <p className="mb-4 text-sm text-ink-faint">
        Period: today ({date}) · Reporting timezone: {activeZoneLabel} · All metrics computed client-side from the
        same endpoints the rest of the portal uses — no separate metrics service exists.
      </p>

      <div className="mb-4 rounded-lg border border-dashed border-border p-3 text-xs text-ink-faint">
        Export is not available — no backend export capability exists for these metrics yet.
      </div>

      <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
        <MetricRow
          label="Departure punctuality"
          value={departed.length === 0 ? "No departures recorded" : `${Math.round((onTime.length / departed.length) * 100)}%`}
          definition="Departures within 15 minutes of scheduled off-block."
          denominator="Flights with a recorded actual off-block time (not all flights, and not scheduled flights still pending departure)."
        />
        <MetricRow
          label="Turnaround duration (average)"
          value={avgTurnaroundMinutes === null ? "No completed turnarounds yet" : `${Math.round(avgTurnaroundMinutes)} min`}
          definition="Average actual off-block minus actual on-block."
          denominator="Flights with both actual on-block and off-block times recorded."
        />
        <MetricRow
          label="Milestone completeness"
          value={expectedTasks === 0 ? "No active turnarounds" : `${Math.round((completedTasks / expectedTasks) * 100)}%`}
          definition="Tasks marked COMPLETE across all currently fetched turnarounds."
          denominator="Total tasks expected by the standard turnaround template, across turnarounds that have been started."
        />
        <MetricRow
          label="Stand utilization"
          value={totalStandMinutes === 0 ? "No stands configured" : `${Math.round((occupiedMinutes / totalStandMinutes) * 100)}%`}
          definition="Occupied assignment minutes divided by total available stand-minutes for the day."
          denominator={`${standsQuery.data?.length ?? 0} stands × 24h, for ${date}.`}
        />
        <MetricRow
          label="Incident resolution time (average)"
          value={avgResolutionMinutes === null ? "No resolved incidents yet" : `${Math.round(avgResolutionMinutes)} min`}
          definition="Average resolvedAt minus openedAt."
          denominator="Incidents with status RESOLVED and a recorded resolvedAt — open/assigned incidents are excluded, never treated as zero."
        />
        <MetricRow
          label="Feed freshness"
          value={flights.length === 0 ? "No flights" : `${Math.round(((flights.length - staleCount) / flights.length) * 100)}%`}
          definition="Share of fetched flights whose updatedAt is within the 5-minute staleness threshold."
          denominator="All currently fetched flights."
        />
      </div>
    </section>
  );
}
