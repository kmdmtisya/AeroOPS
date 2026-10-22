import { ChevronRight } from "lucide-react";
import type { AirportInfo, FlightView } from "../../types";
import { useTimeDisplay } from "../../timeDisplay";
import { AirlineBadge } from "./AirlineBadge";
import { EmptyState } from "../QueryState";
import { FlightStatusBadge } from "./DeparturesTile";

export function ArrivalsTile({
  flights,
  airportIcao,
  airportInfoByCode,
  onViewAll,
  onSelectFlight,
}: {
  flights: FlightView[];
  airportIcao: string | null;
  airportInfoByCode: Record<string, AirportInfo>;
  onViewAll: () => void;
  onSelectFlight: (id: string) => void;
}) {
  const { formatTime } = useTimeDisplay();
  const arrivals = flights
    .filter((f) => airportIcao != null && f.destination === airportIcao)
    .sort((a, b) => (a.scheduledOnBlock ?? "").localeCompare(b.scheduledOnBlock ?? ""));
  const top = arrivals.slice(0, 5);

  return (
    <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
      <div className="mb-2 flex items-center justify-between">
        <h2 className="text-base font-semibold text-ink">Arrivals</h2>
        <button onClick={onViewAll} className="inline-flex items-center gap-0.5 text-sm text-accent hover:underline">
          All arrivals <ChevronRight size={14} />
        </button>
      </div>
      {top.length === 0 ? (
        <EmptyState message="No arrivals." />
      ) : (
        <div className="divide-y divide-border">
          {top.map((f) => {
            const info = airportInfoByCode[f.origin];
            return (
              <button
                key={f.id}
                onClick={() => onSelectFlight(f.id)}
                className="flex w-full items-center gap-3 py-2 text-left hover:bg-surface-sunken"
              >
                <span className="w-14 shrink-0 text-sm text-ink-muted">{formatTime(f.scheduledOnBlock)}</span>
                <span className="w-32 shrink-0">
                  <AirlineBadge carrier={f.carrier} airlineName={f.airlineName} airlineIata={f.airlineIata} />
                </span>
                <span className="min-w-0 flex-1">
                  <span className="block truncate text-sm font-medium text-accent-strong">
                    {info?.city ?? info?.name ?? f.origin}
                  </span>
                  <span className="flex items-center gap-1 text-xs text-ink-faint">
                    {info?.iataCode && <span className="rounded border border-border px-1">{info.iataCode}</span>}
                    <span className="rounded border border-border px-1">{f.origin}</span>
                    <span>
                      {f.carrier}
                      {f.flightNumber}
                    </span>
                  </span>
                </span>
                <span className="shrink-0">
                  <FlightStatusBadge
                    flight={f}
                    scheduled={f.scheduledOnBlock}
                    estimated={f.estimatedOnBlock}
                    actual={f.actualOnBlock}
                    actualLabel="Landed"
                    estimatedLabel="Estimated"
                  />
                </span>
              </button>
            );
          })}
        </div>
      )}
      <div className="mt-2 border-t border-border pt-2 text-sm">
        <span className="font-semibold text-ink">{arrivals.length}</span>{" "}
        <span className="text-ink-faint">arrivals today</span>
      </div>
    </div>
  );
}
