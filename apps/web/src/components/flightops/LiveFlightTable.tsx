import { useMemo, useState } from "react";
import { ArrowDown, ArrowUp } from "lucide-react";
import type { FlightOpsDirection, FlightOpsQueryParams, FlightView } from "../../types";
import { useTimeDisplay } from "../../timeDisplay";
import { LifecycleBadge, StaleBadge } from "../StatusBadges";
import { isStale } from "../../format";
import { AirlineBadge } from "./AirlineBadge";
import { EmptyState } from "../QueryState";

const NOT_PROVIDED = <span className="text-ink-faint">—</span>;
const PAGE_SIZES = [20, 50, 100] as const;

type SortKey = "flight" | "scheduled" | "delay";

/** Applies the exact same filters as the backend's FlightOpsMetricsService cohort rules
 * (direction/airline/terminal/city/status/range), so this table's rows are always a
 * subset consistent with the KPI numbers above it — see api.ts's fetchFlightOpsDashboard
 * for the shared FlightOpsQueryParams shape. */
export function filterFlights(flights: FlightView[], airportIcao: string | null, params: FlightOpsQueryParams): FlightView[] {
  const direction = params.direction ?? "ALL";
  const rangeStart = params.rangeStart ? new Date(params.rangeStart).getTime() : null;
  const rangeEnd = params.rangeEnd ? new Date(params.rangeEnd).getTime() : null;

  return flights.filter((f) => {
    const isArrival = airportIcao != null && f.destination === airportIcao;
    const isDeparture = airportIcao != null && f.origin === airportIcao;
    if (direction === "ARRIVAL" && !isArrival) return false;
    if (direction === "DEPARTURE" && !isDeparture) return false;
    if (direction === "ALL" && !isArrival && !isDeparture) return false;

    if (params.airline) {
      const label = f.airlineName ?? f.carrier;
      if (label.toLowerCase() !== params.airline.toLowerCase() && f.carrier.toLowerCase() !== params.airline.toLowerCase()) {
        return false;
      }
    }
    if (params.terminal) {
      if (f.originTerminal !== params.terminal && f.destinationTerminal !== params.terminal) return false;
    }
    if (params.status === "CANCELLED" && !f.cancelled) return false;
    if (params.status === "DIVERTED" && !f.diverted) return false;

    if (rangeStart != null && rangeEnd != null) {
      const relevantScheduled = isArrival ? f.scheduledOnBlock : f.scheduledOffBlock;
      if (!relevantScheduled) return false;
      const t = new Date(relevantScheduled).getTime();
      if (t < rangeStart || t >= rangeEnd) return false;
    }
    return true;
  });
}

function delayMinutes(flight: FlightView, arrival: boolean): number | null {
  const scheduled = arrival ? flight.scheduledOnBlock : flight.scheduledOffBlock;
  const actual = arrival ? flight.actualOnBlock : flight.actualOffBlock;
  if (!scheduled || !actual) return null;
  return Math.round((new Date(actual).getTime() - new Date(scheduled).getTime()) / 60_000);
}

function DelayCell({ minutes }: { minutes: number | null }) {
  if (minutes == null) return NOT_PROVIDED;
  if (minutes < 0) return <span className="text-success">Early by {Math.abs(minutes)} min</span>;
  if (minutes < 15) return <span className="text-ink-muted">{minutes} min</span>;
  if (minutes < 60) return <span className="font-medium text-warning">{minutes} min late</span>;
  return <span className="font-medium text-critical">{minutes} min late</span>;
}

export function LiveFlightTable({
  flights,
  airportIcao,
  direction,
  onSelectFlight,
}: {
  flights: FlightView[];
  airportIcao: string | null;
  direction: FlightOpsDirection;
  onSelectFlight: (flightId: string) => void;
}) {
  const { formatTime } = useTimeDisplay();
  const [sortKey, setSortKey] = useState<SortKey>("scheduled");
  const [sortAsc, setSortAsc] = useState(true);
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState<number>(50);

  const isArrivalFor = (f: FlightView) => airportIcao != null && f.destination === airportIcao;

  const sorted = useMemo(() => {
    const copy = [...flights];
    copy.sort((a, b) => {
      let cmp = 0;
      if (sortKey === "flight") cmp = `${a.carrier}${a.flightNumber}`.localeCompare(`${b.carrier}${b.flightNumber}`);
      else if (sortKey === "delay") {
        const da = delayMinutes(a, isArrivalFor(a)) ?? -Infinity;
        const db = delayMinutes(b, isArrivalFor(b)) ?? -Infinity;
        cmp = da - db;
      } else {
        const sa = isArrivalFor(a) ? a.scheduledOnBlock : a.scheduledOffBlock;
        const sb = isArrivalFor(b) ? b.scheduledOnBlock : b.scheduledOffBlock;
        cmp = (sa ?? "").localeCompare(sb ?? "");
      }
      return sortAsc ? cmp : -cmp;
    });
    return copy;
  }, [flights, sortKey, sortAsc]);

  const totalPages = Math.max(1, Math.ceil(sorted.length / pageSize));
  const pageRows = sorted.slice(page * pageSize, (page + 1) * pageSize);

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

  if (flights.length === 0) {
    return <EmptyState message="No flights match the current filters." />;
  }

  return (
    <div>
      <div className="overflow-x-auto rounded-xl border border-border bg-surface-raised shadow-card dark:shadow-card-dark scroll-thin">
        <table className="w-full min-w-[1100px] text-sm">
          <thead className="sticky top-0 border-b border-border bg-surface-sunken">
            <tr>
              <SortHeader label="Flight" sortKeyName="flight" />
              <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-faint">
                {direction === "DEPARTURE" ? "Destination" : "Origin"}
              </th>
              <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-faint">Aircraft</th>
              <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-faint">Terminal/Gate</th>
              <SortHeader label="Scheduled" sortKeyName="scheduled" />
              <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-faint">Estimated</th>
              <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-faint">Actual</th>
              <SortHeader label="Delay" sortKeyName="delay" />
              <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-faint">Status</th>
              <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-faint">Updated</th>
            </tr>
          </thead>
          <tbody>
            {pageRows.map((flight) => {
              const arrival = isArrivalFor(flight);
              const scheduled = arrival ? flight.scheduledOnBlock : flight.scheduledOffBlock;
              const estimated = arrival ? flight.estimatedOnBlock : flight.estimatedOffBlock;
              const actual = arrival ? flight.actualOnBlock : flight.actualOffBlock;
              const terminal = arrival ? flight.destinationTerminal : flight.originTerminal;
              const gate = arrival ? flight.destinationGate : flight.originGate;
              const routeCode = arrival ? flight.origin : flight.destination;

              return (
                <tr
                  key={flight.id}
                  className={`cursor-pointer border-b border-border last:border-0 hover:bg-surface-sunken ${
                    isStale(flight.updatedAt) ? "bg-warning-soft" : ""
                  }`}
                  onClick={() => onSelectFlight(flight.id)}
                >
                  <td className="px-3 py-2">
                    <AirlineBadge carrier={flight.carrier} airlineName={flight.airlineName} airlineIata={flight.airlineIata} />
                    <div className="text-xs text-ink-faint">
                      {flight.carrier}
                      {flight.flightNumber}
                    </div>
                    {(flight.cancelled || flight.diverted) && (
                      <div className="mt-0.5 text-xs font-medium text-critical">{flight.cancelled ? "Cancelled" : "Diverted"}</div>
                    )}
                  </td>
                  <td className="whitespace-nowrap px-3 py-2 text-ink-muted">{routeCode}</td>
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
                  <td className="whitespace-nowrap px-3 py-2 text-ink-muted">
                    {terminal || gate ? `${terminal ?? "—"} / ${gate ?? "—"}` : NOT_PROVIDED}
                  </td>
                  <td className="whitespace-nowrap px-3 py-2 text-ink-muted" title={arrival ? "Scheduled IN" : "Scheduled OUT"}>
                    {formatTime(scheduled)}
                  </td>
                  <td className="whitespace-nowrap px-3 py-2 text-ink-muted" title={arrival ? "Expected IN" : "Expected OUT"}>
                    {formatTime(estimated)}
                  </td>
                  <td className="whitespace-nowrap px-3 py-2 text-ink-muted" title={arrival ? "Actual IN" : "Actual OUT"}>
                    {formatTime(actual)}
                  </td>
                  <td className="whitespace-nowrap px-3 py-2">
                    <DelayCell minutes={delayMinutes(flight, arrival)} />
                  </td>
                  <td className="whitespace-nowrap px-3 py-2">
                    <LifecycleBadge lifecycle={flight.lifecycle} />
                  </td>
                  <td className="whitespace-nowrap px-3 py-2 text-ink-muted">
                    <div className="flex items-center gap-2">
                      {formatTime(flight.updatedAt)}
                      {isStale(flight.updatedAt) && <StaleBadge />}
                    </div>
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>

      <div className="mt-3 flex items-center justify-between text-xs text-ink-faint">
        <span>
          Showing {page * pageSize + 1}–{Math.min((page + 1) * pageSize, sorted.length)} of {sorted.length} flights
        </span>
        <div className="flex items-center gap-2">
          <label className="flex items-center gap-1">
            Rows:
            <select
              value={pageSize}
              onChange={(e) => {
                setPageSize(Number(e.target.value));
                setPage(0);
              }}
              className="rounded-lg border border-border bg-surface-raised px-1 py-0.5"
            >
              {PAGE_SIZES.map((size) => (
                <option key={size} value={size}>
                  {size}
                </option>
              ))}
            </select>
          </label>
          <button
            disabled={page === 0}
            onClick={() => setPage((p) => Math.max(0, p - 1))}
            className="rounded-lg border border-border px-2 py-1 disabled:opacity-40"
          >
            Prev
          </button>
          <span>
            Page {page + 1} of {totalPages}
          </span>
          <button
            disabled={page >= totalPages - 1}
            onClick={() => setPage((p) => Math.min(totalPages - 1, p + 1))}
            className="rounded-lg border border-border px-2 py-1 disabled:opacity-40"
          >
            Next
          </button>
        </div>
      </div>
    </div>
  );
}
