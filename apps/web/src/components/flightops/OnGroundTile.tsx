import { ChevronRight } from "lucide-react";
import type { FlightView } from "../../types";
import { AirlineBadge } from "./AirlineBadge";
import { EmptyState } from "../QueryState";

/** A flight has physically arrived but not yet departed again in exactly these lifecycle
 * states — see FlightLeg's lifecycle derivation (SCHEDULED/INBOUND precede touchdown,
 * OFF_BLOCK/CANCELLED follow or preclude it). */
const ON_GROUND_LIFECYCLES = new Set(["ON_BLOCK", "TURNAROUND", "READY"]);

function minutesAgoLabel(iso: string): string {
  const minutes = Math.max(0, Math.round((Date.now() - new Date(iso).getTime()) / 60_000));
  if (minutes < 1) return "just now";
  if (minutes < 60) return `${minutes} min. ago`;
  const hours = Math.floor(minutes / 60);
  return `${hours}h ${minutes % 60}m ago`;
}

export function OnGroundTile({
  flights,
  onViewAll,
  onSelectFlight,
}: {
  flights: FlightView[];
  onViewAll: () => void;
  onSelectFlight: (id: string) => void;
}) {
  const onGround = flights
    .filter((f) => ON_GROUND_LIFECYCLES.has(f.lifecycle))
    .sort((a, b) => (b.updatedAt ?? "").localeCompare(a.updatedAt ?? ""));
  const top = onGround.slice(0, 5);

  return (
    <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
      <div className="mb-2 flex items-center justify-between">
        <h2 className="text-base font-semibold text-ink">On ground</h2>
        <button onClick={onViewAll} className="inline-flex items-center gap-0.5 text-sm text-accent hover:underline">
          All on ground <ChevronRight size={14} />
        </button>
      </div>
      {top.length === 0 ? (
        <EmptyState message="No aircraft currently on ground." />
      ) : (
        <div className="divide-y divide-border">
          {top.map((f) => (
            <button
              key={f.id}
              onClick={() => onSelectFlight(f.id)}
              className="flex w-full items-center gap-3 py-2 text-left hover:bg-surface-sunken"
            >
              <span className="w-32 shrink-0">
                <AirlineBadge carrier={f.carrier} airlineName={f.airlineName} airlineIata={f.airlineIata} />
              </span>
              <span className="min-w-0 flex-1 truncate text-sm text-ink">
                {f.aircraftType ?? (
                  <span className="text-ink-faint">
                    {f.carrier}
                    {f.flightNumber}
                  </span>
                )}
                {f.aircraftRegistration && (
                  <span className="ml-2 rounded border border-border px-1 text-xs text-ink-faint">
                    {f.aircraftRegistration}
                  </span>
                )}
              </span>
              <span className="shrink-0 text-xs text-ink-faint">{minutesAgoLabel(f.updatedAt)}</span>
            </button>
          ))}
        </div>
      )}
      <div className="mt-2 border-t border-border pt-2 text-sm">
        <span className="font-semibold text-ink">{onGround.length}</span>{" "}
        <span className="text-ink-faint">aircraft on ground</span>
      </div>
    </div>
  );
}
