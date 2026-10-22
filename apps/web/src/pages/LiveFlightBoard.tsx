import { useMemo } from "react";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useSearchParams } from "react-router-dom";
import { RefreshCw, RotateCcw } from "lucide-react";
import { fetchAirportReference, fetchFlightOpsDashboard, fetchFlights } from "../api";
import { usePolling } from "../polling";
import { useTimeDisplay } from "../timeDisplay";
import { KpiCard } from "../components/KpiCard";
import { ErrorState, LoadingState, NoDataNote } from "../components/QueryState";
import { TrafficByHourChart } from "../components/charts/TrafficByHourChart";
import { DelayDistributionChart } from "../components/charts/DelayDistributionChart";
import { DelaysSummaryChart } from "../components/charts/DelaysSummaryChart";
import { PunctualityTrendChart } from "../components/charts/PunctualityTrendChart";
import { RouteInsightsChart } from "../components/charts/RouteInsightsChart";
import { OperationalExceptionsPanel } from "../components/flightops/OperationalExceptionsPanel";
import { LiveFlightTable, filterFlights } from "../components/flightops/LiveFlightTable";
import { FlightDetailDrawer } from "../components/flightops/FlightDetailDrawer";
import { DeparturesTile } from "../components/flightops/DeparturesTile";
import { ArrivalsTile } from "../components/flightops/ArrivalsTile";
import { OnGroundTile } from "../components/flightops/OnGroundTile";
import type { FlightOpsDirection, FlightOpsQueryParams, FlightOpsStatusFilter } from "../types";

const FLIGHT_BOARD_TABLE_ID = "live-flight-board-table";

function scrollToFlightBoardTable() {
  document.getElementById(FLIGHT_BOARD_TABLE_ID)?.scrollIntoView({ behavior: "smooth", block: "start" });
}

function otpLabel(value: number | null): string {
  return value == null ? "Not available" : `${value.toFixed(0)}%`;
}

export default function LiveFlightBoard() {
  const [searchParams, setSearchParams] = useSearchParams();
  const queryClient = useQueryClient();
  const { formatDateTime } = useTimeDisplay();
  const { intervalMs } = usePolling();

  const direction = (searchParams.get("direction") as FlightOpsDirection) ?? "ALL";
  const airline = searchParams.get("airline") ?? "";
  const terminal = searchParams.get("terminal") ?? "";
  const city = searchParams.get("city") ?? "";
  const status = (searchParams.get("status") as FlightOpsStatusFilter) ?? "ALL";
  const search = searchParams.get("search") ?? "";

  function setParam(key: string, value: string) {
    const next = new URLSearchParams(searchParams);
    if (value) next.set(key, value);
    else next.delete(key);
    setSearchParams(next, { replace: true });
  }

  function resetFilters() {
    setSearchParams({}, { replace: true });
  }

  const queryParams: FlightOpsQueryParams = useMemo(
    () => ({
      direction,
      airline: airline || undefined,
      terminal: terminal || undefined,
      city: city || undefined,
      status,
    }),
    [direction, airline, terminal, city, status]
  );

  const dashboardQuery = useQuery({
    queryKey: ["dashboard", "flight-ops", queryParams],
    queryFn: () => fetchFlightOpsDashboard(queryParams),
    refetchInterval: intervalMs || false,
  });
  const flightsQuery = useQuery({ queryKey: ["flights"], queryFn: fetchFlights, refetchInterval: intervalMs || false });

  const dashboard = dashboardQuery.data;
  const airportIcao = dashboard?.airport.icaoCode ?? null;

  const routeCodes = useMemo(
    () => Array.from(new Set((flightsQuery.data ?? []).flatMap((f) => [f.origin, f.destination]))).sort(),
    [flightsQuery.data]
  );
  const airportReferenceQuery = useQuery({
    queryKey: ["airports", "reference", routeCodes],
    queryFn: () => fetchAirportReference(routeCodes),
    enabled: routeCodes.length > 0,
  });
  const airportInfoByCode = airportReferenceQuery.data ?? {};

  const visibleFlights = useMemo(() => {
    let list = filterFlights(flightsQuery.data ?? [], airportIcao, queryParams);
    if (search.trim()) {
      const q = search.toLowerCase();
      list = list.filter(
        (f) =>
          `${f.carrier}${f.flightNumber}`.toLowerCase().includes(q) ||
          (f.aircraftRegistration ?? "").toLowerCase().includes(q) ||
          f.origin.toLowerCase().includes(q) ||
          f.destination.toLowerCase().includes(q)
      );
    }
    return list;
  }, [flightsQuery.data, airportIcao, queryParams, search]);

  const airlines = useMemo(
    () => Array.from(new Set((flightsQuery.data ?? []).map((f) => f.airlineName ?? f.carrier))).sort(),
    [flightsQuery.data]
  );
  const terminals = useMemo(
    () =>
      Array.from(
        new Set(
          (flightsQuery.data ?? [])
            .flatMap((f) => [f.originTerminal, f.destinationTerminal])
            .filter((t): t is string => !!t)
        )
      ).sort(),
    [flightsQuery.data]
  );
  const cities = useMemo(
    () =>
      Array.from(
        new Set(dashboard ? [...dashboard.topOriginsForArrivals, ...dashboard.topDestinationsForDepartures].map((r) => r.city).filter((c): c is string => !!c) : [])
      ).sort(),
    [dashboard]
  );

  const [selectedFlightId, setSelectedFlightIdState] = useMemo(() => {
    const id = searchParams.get("flight");
    return [id, (next: string | null) => setParam("flight", next ?? "")] as const;
  }, [searchParams]);

  if (dashboardQuery.isLoading) return <LoadingState label="Loading live flight board…" />;
  if (dashboardQuery.error) {
    return <ErrorState message={`Could not load the flight-ops dashboard: ${(dashboardQuery.error as Error).message}`} />;
  }
  if (!dashboard) return null;

  const providerUnavailable = dashboard.sourceSystemsPresent.length === 0;

  return (
    <section className="space-y-4">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h1 className="text-xl font-semibold text-ink">DXB Flight Operations</h1>
          <p className="text-sm text-ink-muted">
            {dashboard.airport.name} ({dashboard.airport.icaoCode ?? "—"}
            {dashboard.airport.iataCode ? ` / ${dashboard.airport.iataCode}` : ""})
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2 text-xs text-ink-faint">
          <span>
            Source: {dashboard.sourceSystemsPresent.join(", ") || "none"} · Generated {formatDateTime(dashboard.generatedAt)} ·
            Refreshes every {intervalMs ? `${Math.round(intervalMs / 1000)}s` : "manually"}
          </span>
          <button
            onClick={() => queryClient.invalidateQueries({ queryKey: ["dashboard", "flight-ops"] })}
            className="inline-flex items-center gap-1 rounded-lg border border-border px-2 py-1 text-ink-muted hover:bg-surface-sunken"
          >
            <RefreshCw size={12} /> Refresh now
          </button>
        </div>
      </div>

      {providerUnavailable && (
        <div className="rounded-lg border border-warning/40 bg-warning-soft px-4 py-2 text-sm text-warning">
          No flight data source is currently reporting data for this airport. The Live Flight Board shows "Not
          available" for every metric until a feed (simulated, OpenSky, or FlightAware) has ingested at least one
          flight.
        </div>
      )}

      <div className="flex flex-wrap items-center gap-2 rounded-xl border border-border bg-surface-raised p-3">
        <input
          value={search}
          onChange={(e) => setParam("search", e.target.value)}
          placeholder="Search flight, registration, route…"
          className="w-56 rounded-lg border border-border bg-surface px-2 py-1.5 text-sm placeholder:text-ink-faint focus:outline-none"
        />
        <div className="flex rounded-lg border border-border text-sm">
          {(["ARRIVAL", "DEPARTURE", "ALL"] as const).map((d) => (
            <button
              key={d}
              onClick={() => setParam("direction", d)}
              className={`px-3 py-1.5 ${direction === d ? "bg-accent-soft font-medium text-accent-strong" : "text-ink-muted hover:bg-surface-sunken"}`}
            >
              {d === "ARRIVAL" ? "Arrivals" : d === "DEPARTURE" ? "Departures" : "All"}
            </button>
          ))}
        </div>
        <select
          value={airline}
          onChange={(e) => setParam("airline", e.target.value)}
          className="rounded-lg border border-border bg-surface px-2 py-1.5 text-sm"
        >
          <option value="">All airlines</option>
          {airlines.map((a) => (
            <option key={a} value={a}>
              {a}
            </option>
          ))}
        </select>
        {terminals.length > 0 && (
          <select
            value={terminal}
            onChange={(e) => setParam("terminal", e.target.value)}
            className="rounded-lg border border-border bg-surface px-2 py-1.5 text-sm"
          >
            <option value="">All terminals</option>
            {terminals.map((t) => (
              <option key={t} value={t}>
                {t}
              </option>
            ))}
          </select>
        )}
        {cities.length > 0 && (
          <select
            value={city}
            onChange={(e) => setParam("city", e.target.value)}
            className="rounded-lg border border-border bg-surface px-2 py-1.5 text-sm"
          >
            <option value="">All cities</option>
            {cities.map((c) => (
              <option key={c} value={c}>
                {c}
              </option>
            ))}
          </select>
        )}
        <select
          value={status}
          onChange={(e) => setParam("status", e.target.value)}
          className="rounded-lg border border-border bg-surface px-2 py-1.5 text-sm"
        >
          <option value="ALL">All statuses</option>
          <option value="CANCELLED">Cancelled</option>
          <option value="DIVERTED">Diverted</option>
        </select>
        <button
          onClick={resetFilters}
          className="inline-flex items-center gap-1 rounded-lg border border-border px-2 py-1.5 text-sm text-ink-muted hover:bg-surface-sunken"
        >
          <RotateCcw size={14} /> Reset filters
        </button>
      </div>

      <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-6">
        <KpiCard
          label="Scheduled arrivals"
          value={dashboard.kpis.scheduledArrivals}
          definition="Flights whose scheduled on-block time falls in the selected range, destination = this airport."
          window="Selected range"
        />
        <KpiCard
          label="Scheduled departures"
          value={dashboard.kpis.scheduledDepartures}
          definition="Flights whose scheduled off-block time falls in the selected range, origin = this airport."
          window="Selected range"
        />
        <KpiCard
          label="Arrival OTP (A15)"
          value={otpLabel(dashboard.kpis.arrivalOtp.onTimePercent)}
          definition={`% of arrivals with actual on-block within 15 min of scheduled, among arrivals with both times recorded (n=${dashboard.kpis.arrivalOtp.eligibleCount}/${dashboard.kpis.arrivalOtp.cohortSizeExcludingCancelledDiverted}). ${
            dashboard.kpis.arrivalOtp.provisional ? "Provisional — period not yet complete." : ""
          }`}
          window="Selected range"
          tone={dashboard.kpis.arrivalOtp.onTimePercent != null && dashboard.kpis.arrivalOtp.onTimePercent < 70 ? "warning" : "neutral"}
        />
        <KpiCard
          label="Departure OTP (D15)"
          value={otpLabel(dashboard.kpis.departureOtp.onTimePercent)}
          definition={`% of departures with actual off-block within 15 min of scheduled, among departures with both times recorded (n=${dashboard.kpis.departureOtp.eligibleCount}/${dashboard.kpis.departureOtp.cohortSizeExcludingCancelledDiverted}). ${
            dashboard.kpis.departureOtp.provisional ? "Provisional — period not yet complete." : ""
          }`}
          window="Selected range"
          tone={dashboard.kpis.departureOtp.onTimePercent != null && dashboard.kpis.departureOtp.onTimePercent < 70 ? "warning" : "neutral"}
        />
        <KpiCard
          label="Flights with delay"
          value={dashboard.kpis.flightsWithCurrentDelayIndication}
          definition="Non-cancelled/diverted flights with a current (actual or estimated) delay of 15 minutes or more."
          window="Selected range"
          tone={dashboard.kpis.flightsWithCurrentDelayIndication > 0 ? "warning" : "neutral"}
        />
        <KpiCard
          label="Cancelled/diverted"
          value={dashboard.kpis.cancelledOrDivertedCount}
          definition="Flights cancelled or diverted in the selected range — excluded from the OTP calculations above, reported here separately."
          window="Selected range"
          tone={dashboard.kpis.cancelledOrDivertedCount > 0 ? "critical" : "neutral"}
        />
      </div>

      <div className="grid gap-4 lg:grid-cols-2">
        <DeparturesTile
          flights={flightsQuery.data ?? []}
          airportIcao={airportIcao}
          airportInfoByCode={airportInfoByCode}
          onViewAll={() => {
            setParam("direction", "DEPARTURE");
            scrollToFlightBoardTable();
          }}
          onSelectFlight={(id) => setSelectedFlightIdState(id)}
        />
        <ArrivalsTile
          flights={flightsQuery.data ?? []}
          airportIcao={airportIcao}
          airportInfoByCode={airportInfoByCode}
          onViewAll={() => {
            setParam("direction", "ARRIVAL");
            scrollToFlightBoardTable();
          }}
          onSelectFlight={(id) => setSelectedFlightIdState(id)}
        />
      </div>

      <div className="grid gap-4 lg:grid-cols-2">
        <OnGroundTile
          flights={flightsQuery.data ?? []}
          onViewAll={() => {
            setParam("direction", "ALL");
            scrollToFlightBoardTable();
          }}
          onSelectFlight={(id) => setSelectedFlightIdState(id)}
        />
        <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
          <div className="mb-2 flex items-baseline gap-2">
            <h2 className="text-base font-semibold text-ink">Delays</h2>
            <span className="text-xs text-ink-faint">Selected range</span>
          </div>
          <DelaysSummaryChart distribution={dashboard.actualDelayDistribution} />
        </div>
      </div>

      <div className="grid gap-4 lg:grid-cols-2">
        <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
          <h2 className="mb-2 text-sm font-semibold text-ink">Traffic by hour (airport-local)</h2>
          <TrafficByHourChart data={dashboard.hourlyTraffic} />
        </div>
        <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
          <h2 className="mb-2 text-sm font-semibold text-ink">Delay distribution</h2>
          <DelayDistributionChart actual={dashboard.actualDelayDistribution} expected={dashboard.expectedDelayDistribution} />
        </div>
        <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
          <h2 className="mb-2 text-sm font-semibold text-ink">Punctuality trend</h2>
          <PunctualityTrendChart points={dashboard.otpTrend} />
        </div>
        <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
          <h2 className="mb-2 text-sm font-semibold text-ink">Route &amp; city insights</h2>
          <RouteInsightsChart
            origins={dashboard.topOriginsForArrivals}
            destinations={dashboard.topDestinationsForDepartures}
            onBarClick={(entry) => setParam("city", entry.city ?? "")}
          />
        </div>
      </div>

      <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
        <h2 className="mb-3 text-sm font-semibold text-ink">Operational exceptions</h2>
        <OperationalExceptionsPanel exceptions={dashboard.exceptions} onSelect={(id) => setSelectedFlightIdState(id)} />
      </div>

      <div id={FLIGHT_BOARD_TABLE_ID}>
        <div className="mb-2 flex items-center justify-between">
          <h2 className="text-sm font-semibold text-ink">Flight board</h2>
          <span className="text-xs text-ink-faint">{visibleFlights.length} flights</span>
        </div>
        {flightsQuery.isLoading ? (
          <LoadingState label="Loading flights…" />
        ) : visibleFlights.length === 0 ? (
          <NoDataNote reason="no flights match the current filters" />
        ) : (
          <LiveFlightTable
            flights={visibleFlights}
            airportIcao={airportIcao}
            direction={direction}
            onSelectFlight={(id) => setSelectedFlightIdState(id)}
          />
        )}
      </div>

      {selectedFlightId && <FlightDetailDrawer flightId={selectedFlightId} onClose={() => setSelectedFlightIdState(null)} />}
    </section>
  );
}
