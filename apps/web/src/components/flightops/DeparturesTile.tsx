import { ChevronRight } from "lucide-react";
import type { AirportInfo, FlightView } from "../../types";
import { useTimeDisplay } from "../../timeDisplay";
import { AirlineBadge } from "./AirlineBadge";
import { Badge, type BadgeTone } from "../Badge";
import { EmptyState } from "../QueryState";

/** Reuses this app's own on-time thresholds (< 15 min / 15-59 min / 60+ min — see
 * FlightOpsMetricsService's canonical boundaries, already unit-tested) rather than
 * inventing new ones to color a status pill. */
function delayTone(scheduled: string | null, compare: string | null): BadgeTone {
  if (!scheduled || !compare) return "neutral";
  const minutes = (new Date(compare).getTime() - new Date(scheduled).getTime()) / 60_000;
  if (minutes < 15) return "success";
  if (minutes < 60) return "warning";
  return "critical";
}

export function FlightStatusBadge({
  flight,
  scheduled,
  estimated,
  actual,
  actualLabel,
  estimatedLabel,
}: {
  flight: FlightView;
  scheduled: string | null;
  estimated: string | null;
  actual: string | null;
  actualLabel: string;
  estimatedLabel: string;
}) {
  const { formatTime } = useTimeDisplay();

  if (flight.cancelled) return <Badge tone="critical">Cancelled</Badge>;
  if (flight.diverted) return <Badge tone="critical">Diverted</Badge>;
  if (actual) {
    return (
      <Badge tone={delayTone(scheduled, actual)}>
        {actualLabel} {formatTime(actual)}
      </Badge>
    );
  }
  if (estimated) {
    return (
      <Badge tone={delayTone(scheduled, estimated)}>
        {estimatedLabel} {formatTime(estimated)}
      </Badge>
    );
  }
  return <Badge tone="neutral">Scheduled</Badge>;
}

export function DeparturesTile({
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
  const departures = flights
    .filter((f) => airportIcao != null && f.origin === airportIcao)
    .sort((a, b) => (a.scheduledOffBlock ?? "").localeCompare(b.scheduledOffBlock ?? ""));
  const top = departures.slice(0, 5);

  return (
    <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
      <div className="mb-2 flex items-center justify-between">
        <h2 className="text-base font-semibold text-ink">Departures</h2>
        <button onClick={onViewAll} className="inline-flex items-center gap-0.5 text-sm text-accent hover:underline">
          All departures <ChevronRight size={14} />
        </button>
      </div>
      {top.length === 0 ? (
        <EmptyState message="No departures." />
      ) : (
        <div className="divide-y divide-border">
          {top.map((f) => {
            const info = airportInfoByCode[f.destination];
            return (
              <button
                key={f.id}
                onClick={() => onSelectFlight(f.id)}
                className="flex w-full items-center gap-3 py-2 text-left hover:bg-surface-sunken"
              >
                <span className="w-14 shrink-0 text-sm text-ink-muted">{formatTime(f.scheduledOffBlock)}</span>
                <span className="w-32 shrink-0">
                  <AirlineBadge carrier={f.carrier} airlineName={f.airlineName} airlineIata={f.airlineIata} />
                </span>
                <span className="min-w-0 flex-1">
                  <span className="block truncate text-sm font-medium text-accent-strong">
                    {info?.city ?? info?.name ?? f.destination}
                  </span>
                  <span className="flex items-center gap-1 text-xs text-ink-faint">
                    {info?.iataCode && <span className="rounded border border-border px-1">{info.iataCode}</span>}
                    <span className="rounded border border-border px-1">{f.destination}</span>
                    <span>
                      {f.carrier}
                      {f.flightNumber}
                    </span>
                  </span>
                </span>
                <span className="shrink-0">
                  <FlightStatusBadge
                    flight={f}
                    scheduled={f.scheduledOffBlock}
                    estimated={f.estimatedOffBlock}
                    actual={f.actualOffBlock}
                    actualLabel="Departed"
                    estimatedLabel="Estimated dep."
                  />
                </span>
              </button>
            );
          })}
        </div>
      )}
      <div className="mt-2 border-t border-border pt-2 text-sm">
        <span className="font-semibold text-ink">{departures.length}</span>{" "}
        <span className="text-ink-faint">departures today</span>
      </div>
    </div>
  );
}
