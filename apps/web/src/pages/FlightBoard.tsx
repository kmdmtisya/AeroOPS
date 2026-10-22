import { useMemo, useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { Link } from "react-router-dom";
import { AlertTriangle, ArrowDown, ArrowUp, Search } from "lucide-react";
import { fetchFlights, fetchStandBoard, fetchStands } from "../api";
import { isStale } from "../format";
import { useTimeDisplay } from "../timeDisplay";
import { LifecycleBadge, StaleBadge } from "../components/StatusBadges";
import { RiskCell, TurnaroundProgressCell } from "../components/FlightRowExtras";
import { useFleetRisks, useFleetTurnarounds } from "../hooks/useFleetDerivedData";
import { ErrorState, LoadingState } from "../components/QueryState";
import type { FlightView } from "../types";

type SortKey = "flight" | "scheduledOnBlock" | "lifecycle" | "airline";

function todayIsoDate(): string {
  return new Date().toISOString().slice(0, 10);
}

const NOT_PROVIDED = <span className="text-ink-faint">—</span>;

export default function FlightBoard() {
  const { data: flights, error, isLoading } = useQuery({
    queryKey: ["flights"],
    queryFn: fetchFlights,
  });
  const { data: board } = useQuery({
    queryKey: ["stands", "board", todayIsoDate()],
    queryFn: () => fetchStandBoard(todayIsoDate()),
  });
  const { data: stands } = useQuery({ queryKey: ["stands"], queryFn: fetchStands });

  const { formatTime } = useTimeDisplay();

  const [search, setSearch] = useState("");
  const [lifecycleFilter, setLifecycleFilter] = useState("");
  const [sourceFilter, setSourceFilter] = useState("");
  const [airlineFilter, setAirlineFilter] = useState("");
  const [statusFilter, setStatusFilter] = useState<"" | "cancelled" | "diverted">("");
  const [sortKey, setSortKey] = useState<SortKey>("scheduledOnBlock");
  const [sortAsc, setSortAsc] = useState(true);

  // Assigned stand (from the existing Stand/StandAssignment system of record) is kept
  // deliberately separate from a flight's own reported gate (originGate/destinationGate,
  // from FlightAware) — the two are independent facts unless an explicit airport-config
  // mapping links them, per docs/AEROOPS_EXECUTION_PLAN_PHASE7.md's gate-modeling decision.
  const assignedStandByFlight = useMemo(() => {
    const codeById = new Map((stands ?? []).map((s) => [s.id, s.code]));
    const map = new Map<string, string>();
    for (const a of board ?? []) {
      if (a.status === "ACTIVE") map.set(a.flightLegId, codeById.get(a.standId) ?? a.standId.slice(0, 8));
    }
    return map;
  }, [board, stands]);

  const lifecycles = useMemo(
    () => Array.from(new Set((flights ?? []).map((f) => f.lifecycle))).sort(),
    [flights]
  );
  const sources = useMemo(
    () => Array.from(new Set((flights ?? []).map((f) => f.sourceSystem))).sort(),
    [flights]
  );
  const airlines = useMemo(
    () =>
      Array.from(new Set((flights ?? []).map((f) => f.airlineName ?? f.airlineIata ?? f.carrier).filter(Boolean))).sort(),
    [flights]
  );

  const visibleFlights = useMemo(() => {
    let list = (flights ?? []).filter(
      (f) =>
        (!lifecycleFilter || f.lifecycle === lifecycleFilter) &&
        (!sourceFilter || f.sourceSystem === sourceFilter) &&
        (!airlineFilter || (f.airlineName ?? f.airlineIata ?? f.carrier) === airlineFilter) &&
        (!statusFilter || (statusFilter === "cancelled" ? f.cancelled : f.diverted))
    );
    if (search.trim()) {
      const q = search.toLowerCase();
      list = list.filter(
        (f) =>
          `${f.carrier}${f.flightNumber}`.toLowerCase().includes(q) ||
          f.origin.toLowerCase().includes(q) ||
          f.destination.toLowerCase().includes(q) ||
          (f.airlineName ?? "").toLowerCase().includes(q) ||
          (f.aircraftRegistration ?? "").toLowerCase().includes(q)
      );
    }
    const sorted = [...list].sort((a, b) => {
      let cmp = 0;
      if (sortKey === "flight") cmp = `${a.carrier}${a.flightNumber}`.localeCompare(`${b.carrier}${b.flightNumber}`);
      else if (sortKey === "lifecycle") cmp = a.lifecycle.localeCompare(b.lifecycle);
      else if (sortKey === "airline") cmp = (a.airlineName ?? a.carrier).localeCompare(b.airlineName ?? b.carrier);
      else cmp = (a.scheduledOnBlock ?? "").localeCompare(b.scheduledOnBlock ?? "");
      return sortAsc ? cmp : -cmp;
    });
    return sorted;
  }, [flights, lifecycleFilter, sourceFilter, airlineFilter, statusFilter, search, sortKey, sortAsc]);

  const { risksByFlightId, isLoading: risksLoading } = useFleetRisks(visibleFlights);
  const { turnaroundsByFlightId } = useFleetTurnarounds(visibleFlights);

  function toggleSort(key: SortKey) {
    if (sortKey === key) setSortAsc((a) => !a);
    else {
      setSortKey(key);
      setSortAsc(true);
    }
  }

  function SortHeader({ label, sortKeyName }: { label: string; sortKeyName: SortKey }) {
    const active = sortKey === sortKeyName;
    return (
      <th
        className="cursor-pointer select-none whitespace-nowrap px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-faint"
        onClick={() => toggleSort(sortKeyName)}
      >
        <span className="inline-flex items-center gap-1">
          {label}
          {active && (sortAsc ? <ArrowUp size={12} /> : <ArrowDown size={12} />)}
        </span>
      </th>
    );
  }

  if (isLoading) return <LoadingState label="Loading flights…" />;
  if (error) return <ErrorState message={`Could not load flights: ${(error as Error).message}`} />;

  return (
    <section>
      <h1 className="mb-4 text-xl font-semibold text-ink">Flight Operations Board</h1>

      <div className="mb-4 flex flex-wrap items-center gap-3">
        <div className="flex items-center gap-2 rounded-lg border border-border bg-surface-raised px-3 py-1.5">
          <Search size={14} className="text-ink-faint" />
          <input
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Search flight, route, airline, registration…"
            className="w-64 bg-transparent text-sm text-ink placeholder:text-ink-faint focus:outline-none"
          />
        </div>
        <label className="flex items-center gap-2 text-sm text-ink-muted">
          Lifecycle:
          <select
            value={lifecycleFilter}
            onChange={(e) => setLifecycleFilter(e.target.value)}
            className="rounded-lg border border-border bg-surface-raised px-2 py-1"
          >
            <option value="">All</option>
            {lifecycles.map((lc) => (
              <option key={lc} value={lc}>
                {lc}
              </option>
            ))}
          </select>
        </label>
        <label className="flex items-center gap-2 text-sm text-ink-muted">
          Source:
          <select
            value={sourceFilter}
            onChange={(e) => setSourceFilter(e.target.value)}
            className="rounded-lg border border-border bg-surface-raised px-2 py-1"
          >
            <option value="">All</option>
            {sources.map((s) => (
              <option key={s} value={s}>
                {s}
              </option>
            ))}
          </select>
        </label>
        {airlines.length > 0 && (
          <label className="flex items-center gap-2 text-sm text-ink-muted">
            Airline:
            <select
              value={airlineFilter}
              onChange={(e) => setAirlineFilter(e.target.value)}
              className="rounded-lg border border-border bg-surface-raised px-2 py-1"
            >
              <option value="">All</option>
              {airlines.map((a) => (
                <option key={a} value={a}>
                  {a}
                </option>
              ))}
            </select>
          </label>
        )}
        <label className="flex items-center gap-2 text-sm text-ink-muted">
          Status:
          <select
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value as "" | "cancelled" | "diverted")}
            className="rounded-lg border border-border bg-surface-raised px-2 py-1"
          >
            <option value="">All</option>
            <option value="cancelled">Cancelled</option>
            <option value="diverted">Diverted</option>
          </select>
        </label>
        <span className="text-xs text-ink-faint">{visibleFlights.length} flights</span>
      </div>

      <div className="overflow-x-auto rounded-xl border border-border bg-surface-raised shadow-card dark:shadow-card-dark scroll-thin">
        <table className="w-full min-w-[1300px] text-sm">
          <thead className="border-b border-border bg-surface-sunken">
            <tr>
              <SortHeader label="Flight" sortKeyName="flight" />
              <SortHeader label="Airline" sortKeyName="airline" />
              <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-faint">Route</th>
              <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-faint">Aircraft</th>
              <SortHeader label="Sched. on-block" sortKeyName="scheduledOnBlock" />
              <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-faint">Est.</th>
              <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-faint">Actual</th>
              <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-faint">Reported gate/terminal</th>
              <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-faint">Assigned stand</th>
              <SortHeader label="State" sortKeyName="lifecycle" />
              <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-faint">Turnaround</th>
              <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-faint">Risk</th>
              <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-faint">Updated</th>
            </tr>
          </thead>
          <tbody>
            {visibleFlights.map((flight: FlightView) => (
              <tr
                key={flight.id}
                className={`border-b border-border last:border-0 hover:bg-surface-sunken ${
                  isStale(flight.updatedAt) ? "bg-warning-soft" : ""
                }`}
              >
                <td className="px-3 py-2">
                  <Link to={`/flights/${flight.id}`} className="font-medium text-accent hover:underline">
                    {flight.carrier}
                    {flight.flightNumber}
                  </Link>
                  {(flight.cancelled || flight.diverted) && (
                    <div className="mt-1 flex items-center gap-1 text-xs text-critical">
                      <AlertTriangle size={12} />
                      {flight.cancelled ? "Cancelled" : "Diverted"}
                    </div>
                  )}
                </td>
                <td className="whitespace-nowrap px-3 py-2 text-ink-muted">{flight.airlineName ?? NOT_PROVIDED}</td>
                <td className="whitespace-nowrap px-3 py-2 text-ink-muted">
                  {flight.origin} → {flight.destination}
                </td>
                <td className="whitespace-nowrap px-3 py-2 text-ink-muted">
                  {flight.aircraftRegistration ? (
                    <>
                      {flight.aircraftRegistration}
                      {flight.aircraftType && <span className="text-ink-faint"> · {flight.aircraftType}</span>}
                    </>
                  ) : (
                    NOT_PROVIDED
                  )}
                </td>
                <td className="whitespace-nowrap px-3 py-2 text-ink-muted">{formatTime(flight.scheduledOnBlock)}</td>
                <td className="whitespace-nowrap px-3 py-2 text-ink-muted">{formatTime(flight.estimatedOnBlock)}</td>
                <td className="whitespace-nowrap px-3 py-2 text-ink-muted">{formatTime(flight.actualOnBlock)}</td>
                <td className="whitespace-nowrap px-3 py-2 text-ink-muted">
                  {flight.destinationGate || flight.destinationTerminal ? (
                    <>
                      {flight.destinationGate ?? "—"}
                      {flight.destinationTerminal && <span className="text-ink-faint"> ({flight.destinationTerminal})</span>}
                    </>
                  ) : (
                    NOT_PROVIDED
                  )}
                </td>
                <td className="whitespace-nowrap px-3 py-2 text-ink-muted">
                  {assignedStandByFlight.get(flight.id) ?? "—"}
                </td>
                <td className="whitespace-nowrap px-3 py-2">
                  <LifecycleBadge lifecycle={flight.lifecycle} />
                </td>
                <td className="whitespace-nowrap px-3 py-2">
                  <TurnaroundProgressCell turnaround={turnaroundsByFlightId[flight.id]} />
                </td>
                <td className="whitespace-nowrap px-3 py-2">
                  <RiskCell risk={risksByFlightId[flight.id]} isLoading={risksLoading} />
                </td>
                <td className="whitespace-nowrap px-3 py-2 text-ink-muted">
                  <div className="flex items-center gap-2">
                    {formatTime(flight.updatedAt)}
                    {isStale(flight.updatedAt) && <StaleBadge />}
                  </div>
                </td>
              </tr>
            ))}
            {visibleFlights.length === 0 && (
              <tr>
                <td colSpan={13} className="px-3 py-6 text-center text-ink-faint">
                  No flights match the current filters.
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </div>
    </section>
  );
}
