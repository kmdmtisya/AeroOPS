import { useMemo } from "react";
import { useSearchParams, Link } from "react-router-dom";
import { useQuery } from "@tanstack/react-query";
import { Search, Wrench } from "lucide-react";
import { fetchFlights } from "../api";
import { useTimeDisplay } from "../timeDisplay";
import { LoadingState, ErrorState, EmptyState } from "../components/QueryState";

function todayIso(): string {
  return new Date().toISOString().slice(0, 10);
}

/** Rendering every row past this count noticeably slows the page (confirmed live against
 * this tenant's real ~3,400-flight history, matching LiveFlightTable's own documented
 * scaling note) — narrowing the filters, not a paginated control, is the expected way past
 * this for a search-first board rather than an exhaustively-browsed table. */
const MAX_RENDERED_ROWS = 200;

/**
 * Search surface for the resource-allocation feature (spec §8 "Aircraft Resource Board").
 * Reuses the existing flight list (GET /v1/flights) rather than a second flight index —
 * filters (flight/registration/date/terminal) live in the URL, same convention
 * LiveFlightBoard.tsx already established, so results are shareable/bookmarkable. Opening a
 * row navigates to VisitResourceDetail, which is what actually calls the get-or-create
 * visit endpoint — this page never creates a visit just by listing flights. Defaults to
 * today's date (like FlightBoard.tsx) rather than showing the tenant's entire flight
 * history unfiltered.
 */
export default function AircraftResourceBoard() {
  const [searchParams, setSearchParams] = useSearchParams();
  const query = searchParams.get("q") ?? "";
  const date = searchParams.get("date") ?? todayIso();
  const terminal = searchParams.get("terminal") ?? "";

  const flightsQuery = useQuery({ queryKey: ["flights"], queryFn: fetchFlights });
  const { formatDateTime } = useTimeDisplay();

  const terminals = useMemo(() => {
    const set = new Set<string>();
    (flightsQuery.data ?? []).forEach((f) => {
      if (f.originTerminal) set.add(f.originTerminal);
      if (f.destinationTerminal) set.add(f.destinationTerminal);
    });
    return Array.from(set).sort();
  }, [flightsQuery.data]);

  const results = useMemo(() => {
    const flights = flightsQuery.data ?? [];
    const q = query.trim().toLowerCase();
    return flights.filter((f) => {
      if (date && f.serviceDate !== date) return false;
      if (terminal && f.originTerminal !== terminal && f.destinationTerminal !== terminal) return false;
      if (!q) return true;
      return (
        f.flightNumber.toLowerCase().includes(q) ||
        f.carrier.toLowerCase().includes(q) ||
        (f.aircraftRegistration ?? "").toLowerCase().includes(q) ||
        f.origin.toLowerCase().includes(q) ||
        f.destination.toLowerCase().includes(q)
      );
    });
  }, [flightsQuery.data, query, date, terminal]);

  const setParam = (key: string, value: string) => {
    const next = new URLSearchParams(searchParams);
    if (value) next.set(key, value);
    else next.delete(key);
    setSearchParams(next, { replace: true });
  };

  if (flightsQuery.isLoading) return <LoadingState label="Loading flights…" />;
  if (flightsQuery.error) return <ErrorState message={`Could not load flights: ${(flightsQuery.error as Error).message}`} />;

  return (
    <section className="space-y-4">
      <h1 className="flex items-center gap-2 text-xl font-semibold text-ink">
        <Wrench size={20} /> Aircraft Resource Board
      </h1>

      <div className="flex flex-wrap gap-2">
        <div className="relative">
          <Search size={14} className="absolute left-2 top-1/2 -translate-y-1/2 text-ink-faint" />
          <input
            className="rounded-lg border border-border bg-surface-raised py-1.5 pl-7 pr-3 text-sm"
            placeholder="Flight, registration, route…"
            value={query}
            onChange={(e) => setParam("q", e.target.value)}
          />
        </div>
        <input
          type="date"
          className="rounded-lg border border-border bg-surface-raised px-2 py-1.5 text-sm"
          value={date}
          onChange={(e) => setParam("date", e.target.value)}
        />
        <select
          className="rounded-lg border border-border bg-surface-raised px-2 py-1.5 text-sm"
          value={terminal}
          onChange={(e) => setParam("terminal", e.target.value)}
        >
          <option value="">All terminals</option>
          {terminals.map((t) => (
            <option key={t} value={t}>
              {t}
            </option>
          ))}
        </select>
        {(query || date || terminal) && (
          <button onClick={() => setSearchParams({})} className="text-sm text-ink-faint hover:text-ink">
            Reset filters
          </button>
        )}
      </div>

      {results.length === 0 ? (
        <EmptyState message="No flights match these filters." />
      ) : (
        <div className="overflow-x-auto rounded-xl border border-border bg-surface-raised shadow-card dark:shadow-card-dark">
          {results.length > MAX_RENDERED_ROWS && (
            <p className="border-b border-border px-3 py-2 text-xs text-ink-faint">
              Showing the first {MAX_RENDERED_ROWS} of {results.length} matching flights — narrow the filters to see more.
            </p>
          )}
          <table className="w-full text-sm">
            <thead>
              <tr className="border-b border-border text-left text-ink-faint">
                <th className="px-3 py-2 font-medium">Flight</th>
                <th className="px-3 py-2 font-medium">Route</th>
                <th className="px-3 py-2 font-medium">Registration</th>
                <th className="px-3 py-2 font-medium">Terminal</th>
                <th className="px-3 py-2 font-medium">Scheduled on-block</th>
              </tr>
            </thead>
            <tbody>
              {results.slice(0, MAX_RENDERED_ROWS).map((flight) => (
                <tr key={flight.id} className="border-b border-border/50 hover:bg-surface-sunken">
                  <td className="px-3 py-2">
                    <Link to={`/resources/visits/${flight.id}`} className="font-medium text-accent-strong hover:underline">
                      {flight.carrier}{flight.flightNumber}
                    </Link>
                  </td>
                  <td className="px-3 py-2 text-ink">{flight.origin} → {flight.destination}</td>
                  <td className="px-3 py-2 text-ink">{flight.aircraftRegistration ?? "—"}</td>
                  <td className="px-3 py-2 text-ink">{flight.originTerminal ?? flight.destinationTerminal ?? "—"}</td>
                  <td className="px-3 py-2 text-ink">
                    {flight.scheduledOnBlock ? formatDateTime(flight.scheduledOnBlock) : "—"}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}
