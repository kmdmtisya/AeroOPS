import { useMemo, useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { fetchFlights, fetchStandAssignmentsForStand, fetchStandBoard, fetchStands } from "../api";
import { useTimeDisplay } from "../timeDisplay";
import { StandDiagram } from "../components/StandDiagram";
import { StandTimeline } from "../components/StandTimeline";
import { ErrorState, LoadingState, EmptyState } from "../components/QueryState";

function todayIsoDate(): string {
  return new Date().toISOString().slice(0, 10);
}

export default function StandsWorkspace() {
  const [date, setDate] = useState(todayIsoDate());
  const [selectedStandId, setSelectedStandId] = useState<string | null>(null);
  const { formatTime } = useTimeDisplay();

  const standsQuery = useQuery({ queryKey: ["stands"], queryFn: fetchStands });
  const boardQuery = useQuery({ queryKey: ["stands", "board", date], queryFn: () => fetchStandBoard(date) });
  const flightsQuery = useQuery({ queryKey: ["flights"], queryFn: fetchFlights });
  const historyQuery = useQuery({
    queryKey: ["stand", selectedStandId, "assignments"],
    queryFn: () => fetchStandAssignmentsForStand(selectedStandId!),
    enabled: !!selectedStandId,
  });

  const [flightFilter, setFlightFilter] = useState("");
  const [standFilter, setStandFilter] = useState("");

  const filteredStands = useMemo(() => {
    if (!standsQuery.data) return [];
    if (!standFilter) return standsQuery.data;
    return standsQuery.data.filter((s) => s.code.toLowerCase().includes(standFilter.toLowerCase()));
  }, [standsQuery.data, standFilter]);

  const filteredAssignments = useMemo(() => {
    if (!boardQuery.data) return [];
    if (!flightFilter) return boardQuery.data;
    return boardQuery.data.filter((a) => a.flightLegId.toLowerCase().includes(flightFilter.toLowerCase()));
  }, [boardQuery.data, flightFilter]);

  if (standsQuery.isLoading || boardQuery.isLoading) return <LoadingState label="Loading gates & stands…" />;
  if (standsQuery.error) return <ErrorState message={`Could not load stands: ${(standsQuery.error as Error).message}`} />;
  if (boardQuery.error) return <ErrorState message={`Could not load stand board: ${(boardQuery.error as Error).message}`} />;

  return (
    <section className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-xl font-semibold text-ink">Gates & Stands</h1>
        <div className="flex flex-wrap items-center gap-3">
          <label className="flex items-center gap-2 text-sm text-ink-muted">
            Date:
            <input
              type="date"
              value={date}
              onChange={(e) => setDate(e.target.value)}
              className="rounded-lg border border-border bg-surface-raised px-2 py-1"
            />
          </label>
          <input
            value={standFilter}
            onChange={(e) => setStandFilter(e.target.value)}
            placeholder="Filter by stand code…"
            className="rounded-lg border border-border bg-surface-raised px-2 py-1 text-sm text-ink placeholder:text-ink-faint"
          />
          <input
            value={flightFilter}
            onChange={(e) => setFlightFilter(e.target.value)}
            placeholder="Filter by flight id…"
            className="rounded-lg border border-border bg-surface-raised px-2 py-1 text-sm text-ink placeholder:text-ink-faint"
          />
        </div>
      </div>

      <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
        <h2 className="mb-3 text-sm font-semibold text-ink">Occupancy board</h2>
        <StandDiagram
          stands={filteredStands}
          assignments={filteredAssignments}
          flights={flightsQuery.data ?? []}
          onSelect={setSelectedStandId}
        />
      </div>

      <div>
        <h2 className="mb-3 text-sm font-semibold text-ink">Assignment timeline — {date}</h2>
        <StandTimeline
          stands={filteredStands}
          assignments={filteredAssignments}
          dayStart={new Date(`${date}T00:00:00Z`)}
          flights={flightsQuery.data ?? []}
        />
      </div>

      <div>
        <h2 className="mb-3 text-sm font-semibold text-ink">Stand compatibility</h2>
        <EmptyState message="Stand compatibility rules are not configured in this environment — no compatibility field exists on Stand yet." />
      </div>

      {selectedStandId && (
        <div>
          <h2 className="mb-3 text-sm font-semibold text-ink">
            Assignment history — stand {standsQuery.data?.find((s) => s.id === selectedStandId)?.code ?? selectedStandId}
          </h2>
          {historyQuery.isLoading && <LoadingState label="Loading history…" />}
          {historyQuery.data && historyQuery.data.length === 0 && <EmptyState message="No assignment history for this stand." />}
          {historyQuery.data && historyQuery.data.length > 0 && (
            <div className="overflow-x-auto rounded-xl border border-border bg-surface-raised shadow-card dark:shadow-card-dark scroll-thin">
              <table className="w-full text-sm">
                <thead className="border-b border-border bg-surface-sunken">
                  <tr>
                    <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-faint">Flight</th>
                    <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-faint">Window</th>
                    <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-faint">Status</th>
                    <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-faint">Override</th>
                  </tr>
                </thead>
                <tbody>
                  {historyQuery.data.map((a) => (
                    <tr key={a.id} className="border-b border-border last:border-0">
                      <td className="px-3 py-2 text-ink">{a.flightLegId.slice(0, 8)}</td>
                      <td className="whitespace-nowrap px-3 py-2 text-ink-muted">
                        {formatTime(a.windowStart)} – {formatTime(a.windowEnd)}
                      </td>
                      <td className="px-3 py-2 text-ink-muted">{a.status}</td>
                      <td className="px-3 py-2 text-ink-muted">{a.override ? "Yes" : "No"}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      )}
    </section>
  );
}
