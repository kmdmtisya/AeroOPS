import { useQuery } from "@tanstack/react-query";
import { Link } from "react-router-dom";
import { fetchFlights, fetchTurnaroundForFlight } from "../api";
import { ErrorState, LoadingState, EmptyState } from "../components/QueryState";
import { useTimeDisplay } from "../timeDisplay";
import type { FlightView } from "../types";

function ActiveTurnaroundCard({ flight }: { flight: FlightView }) {
  const { formatTime } = useTimeDisplay();
  const { data: turnaround } = useQuery({
    queryKey: ["turnaround", flight.id],
    queryFn: () => fetchTurnaroundForFlight(flight.id),
  });

  const total = turnaround?.tasks.length ?? 0;
  const done = turnaround?.tasks.filter((t) => t.status === "COMPLETE").length ?? 0;
  const pct = total === 0 ? 0 : Math.round((done / total) * 100);

  return (
    <Link
      to={`/flights/${flight.id}`}
      className="block rounded-xl border border-border bg-surface-raised p-4 shadow-card transition-shadow motion-reduce:transition-none hover:shadow-md dark:shadow-card-dark"
    >
      <div className="mb-2 flex items-center justify-between">
        <span className="font-semibold text-ink">
          {flight.carrier}
          {flight.flightNumber}
        </span>
        <span className="text-xs text-ink-faint">
          {flight.origin} → {flight.destination}
        </span>
      </div>
      <div className="mb-2 h-2 overflow-hidden rounded-full bg-surface-sunken">
        <div className="h-full rounded-full bg-accent" style={{ width: `${pct}%` }} />
      </div>
      <div className="flex items-center justify-between text-xs text-ink-faint">
        <span>
          {done}/{total} tasks complete
        </span>
        <span>On-block {formatTime(flight.actualOnBlock)}</span>
      </div>
    </Link>
  );
}

export default function TurnaroundBoard() {
  const { data: flights, error, isLoading } = useQuery({ queryKey: ["flights"], queryFn: fetchFlights });

  const activeTurnarounds = (flights ?? []).filter((f) => f.lifecycle === "TURNAROUND");

  if (isLoading) return <LoadingState label="Loading turnarounds…" />;
  if (error) return <ErrorState message={`Could not load flights: ${(error as Error).message}`} />;

  return (
    <section>
      <h1 className="mb-4 text-xl font-semibold text-ink">Aircraft Turnaround</h1>
      {activeTurnarounds.length === 0 ? (
        <EmptyState message="No flights are currently in turnaround." />
      ) : (
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
          {activeTurnarounds.map((flight) => (
            <ActiveTurnaroundCard key={flight.id} flight={flight} />
          ))}
        </div>
      )}
    </section>
  );
}
