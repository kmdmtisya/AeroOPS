import { useQuery } from "@tanstack/react-query";
import { Link } from "react-router-dom";
import { X } from "lucide-react";
import { fetchFlight, fetchTurnaroundForFlight } from "../../api";
import { useTimeDisplay } from "../../timeDisplay";
import { LifecycleBadge } from "../StatusBadges";
import { LoadingState, ErrorState } from "../QueryState";
import type { FlightView } from "../../types";

const NOT_PROVIDED = <span className="text-ink-faint">— not provided by source</span>;

function delayExplanation(
  label: string,
  scheduled: string | null,
  observed: string | null,
  formatTime: (v: string | null) => string
): string | null {
  if (!scheduled || !observed) return null;
  const minutes = Math.round((new Date(observed).getTime() - new Date(scheduled).getTime()) / 60_000);
  const sign = minutes >= 0 ? "+" : "";
  return `${label} = Actual (${formatTime(observed)}) − Scheduled (${formatTime(scheduled)}) = ${sign}${minutes} min`;
}

/**
 * Read-only slide-over summarizing one flight — the Live Flight Board's "detail drawer"
 * (per the request's §8), deliberately distinct from the full tabbed /flights/:id page:
 * no mutation actions live here (confirm/reject pairing, complete task, etc.) — those
 * stay on the full page, reached via the "View full flight record" link below, keeping
 * this drawer simple and safe to open from a dense list without side effects.
 */
export function FlightDetailDrawer({ flightId, onClose }: { flightId: string; onClose: () => void }) {
  const { formatTime, formatDateTime } = useTimeDisplay();
  const flightQuery = useQuery({ queryKey: ["flight", flightId], queryFn: () => fetchFlight(flightId) });
  const turnaroundQuery = useQuery({
    queryKey: ["turnaround", flightId],
    queryFn: () => fetchTurnaroundForFlight(flightId),
  });

  return (
    <div className="fixed inset-0 z-50" role="dialog" aria-modal="true" aria-label="Flight detail">
      <div className="absolute inset-0 bg-black/40" onClick={onClose} />
      <div className="absolute inset-y-0 right-0 flex w-full max-w-lg flex-col overflow-y-auto border-l border-border bg-surface-raised shadow-xl scroll-thin">
        <div className="flex items-center justify-between border-b border-border px-4 py-3">
          <h2 className="text-sm font-semibold text-ink">Flight detail</h2>
          <button onClick={onClose} className="rounded-lg p-1 text-ink-faint hover:bg-surface-sunken hover:text-ink" aria-label="Close">
            <X size={18} />
          </button>
        </div>

        <div className="flex-1 space-y-4 p-4">
          {flightQuery.isLoading && <LoadingState label="Loading flight…" />}
          {flightQuery.error && <ErrorState message={`Could not load flight: ${(flightQuery.error as Error).message}`} />}
          {flightQuery.data && <FlightDetailBody flight={flightQuery.data} formatTime={formatTime} formatDateTime={formatDateTime} />}

          {flightQuery.data && (
            <div className="rounded-xl border border-border bg-surface p-3 text-sm">
              <h3 className="mb-1 text-xs font-semibold uppercase tracking-wide text-ink-faint">Related turnaround</h3>
              {turnaroundQuery.isLoading && <span className="text-ink-faint">Loading…</span>}
              {!turnaroundQuery.isLoading && !turnaroundQuery.data && <span className="text-ink-faint">No turnaround started yet.</span>}
              {turnaroundQuery.data && (
                <span className="text-ink-muted">
                  {turnaroundQuery.data.tasks.filter((t) => t.status === "COMPLETE").length}/
                  {turnaroundQuery.data.tasks.length} tasks complete
                </span>
              )}
            </div>
          )}

          {flightQuery.data && (
            <Link
              to={`/flights/${flightQuery.data.id}`}
              className="block rounded-lg border border-border px-3 py-2 text-center text-sm font-medium text-accent hover:bg-surface-sunken"
            >
              View full flight record →
            </Link>
          )}
        </div>
      </div>
    </div>
  );
}

function FlightDetailBody({
  flight,
  formatTime,
  formatDateTime,
}: {
  flight: FlightView;
  formatTime: (v: string | null) => string;
  formatDateTime: (v: string | null) => string;
}) {
  const arrival = delayExplanation("Actual arrival delay", flight.scheduledOnBlock, flight.actualOnBlock, formatTime);
  const departure = delayExplanation("Actual departure delay", flight.scheduledOffBlock, flight.actualOffBlock, formatTime);

  return (
    <div className="space-y-4">
      <div>
        <h1 className="text-lg font-semibold text-ink">
          {flight.carrier}
          {flight.flightNumber}
        </h1>
        <p className="text-sm text-ink-muted">
          {flight.origin} → {flight.destination}
        </p>
        <div className="mt-1 flex items-center gap-2">
          <LifecycleBadge lifecycle={flight.lifecycle} />
          {flight.cancelled && <span className="text-xs font-medium text-critical">Cancelled</span>}
          {flight.diverted && <span className="text-xs font-medium text-critical">Diverted</span>}
        </div>
      </div>

      <div className="rounded-xl border border-border bg-surface p-3">
        <h3 className="mb-2 text-xs font-semibold uppercase tracking-wide text-ink-faint">Aircraft &amp; airline</h3>
        <dl className="grid grid-cols-2 gap-y-2 text-sm">
          <dt className="text-ink-faint">Airline</dt>
          <dd className="text-right text-ink">{flight.airlineName ?? NOT_PROVIDED}</dd>
          <dt className="text-ink-faint">Registration</dt>
          <dd className="text-right text-ink">{flight.aircraftRegistration ?? NOT_PROVIDED}</dd>
          <dt className="text-ink-faint">Aircraft type</dt>
          <dd className="text-right text-ink">{flight.aircraftType ?? NOT_PROVIDED}</dd>
          {flight.codeshares.length > 0 && (
            <>
              <dt className="text-ink-faint">Codeshares</dt>
              <dd className="text-right text-ink">{flight.codeshares.join(", ")}</dd>
            </>
          )}
        </dl>
      </div>

      <div className="rounded-xl border border-border bg-surface p-3">
        <h3 className="mb-2 text-xs font-semibold uppercase tracking-wide text-ink-faint">
          Terminal / gate <span className="font-normal">(as reported by the data source)</span>
        </h3>
        <dl className="grid grid-cols-2 gap-y-2 text-sm">
          <dt className="text-ink-faint">Origin</dt>
          <dd className="text-right text-ink">
            {flight.originTerminal || flight.originGate ? `${flight.originTerminal ?? "—"} / ${flight.originGate ?? "—"}` : NOT_PROVIDED}
          </dd>
          <dt className="text-ink-faint">Destination</dt>
          <dd className="text-right text-ink">
            {flight.destinationTerminal || flight.destinationGate
              ? `${flight.destinationTerminal ?? "—"} / ${flight.destinationGate ?? "—"}`
              : NOT_PROVIDED}
          </dd>
        </dl>
      </div>

      <div className="rounded-xl border border-border bg-surface p-3">
        <h3 className="mb-2 text-xs font-semibold uppercase tracking-wide text-ink-faint">Timeline</h3>
        <table className="w-full text-sm">
          <tbody>
            {[
              ["Scheduled / Est. / Actual OUT", flight.scheduledOffBlock, flight.estimatedOffBlock, flight.actualOffBlock],
              ["Scheduled / Est. / Actual OFF", flight.scheduledTakeoff, flight.estimatedTakeoff, flight.actualTakeoff],
              ["Scheduled / Est. / Actual ON", flight.scheduledLanding, flight.estimatedLanding, flight.actualLanding],
              ["Scheduled / Est. / Actual IN", flight.scheduledOnBlock, flight.estimatedOnBlock, flight.actualOnBlock],
            ].map(([label, s, e, a]) => (
              <tr key={label as string} className="border-b border-border last:border-0">
                <th className="py-1 pr-2 text-left align-top font-medium text-ink-muted">{label}</th>
                <td className="py-1 text-right text-ink">
                  {formatTime(s as string | null)} / {formatTime(e as string | null)} / {formatTime(a as string | null)}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {(arrival || departure) && (
        <div className="rounded-xl border border-border bg-surface p-3 text-sm">
          <h3 className="mb-1 text-xs font-semibold uppercase tracking-wide text-ink-faint">Delay calculation</h3>
          {arrival && <p className="font-mono text-xs text-ink-muted">{arrival}</p>}
          {departure && <p className="font-mono text-xs text-ink-muted">{departure}</p>}
        </div>
      )}

      <div className="rounded-xl border border-border bg-surface p-3 text-sm">
        <h3 className="mb-1 text-xs font-semibold uppercase tracking-wide text-ink-faint">Source</h3>
        <p className="text-ink-muted">
          {flight.sourceSystem} · last updated {formatDateTime(flight.updatedAt)}
        </p>
      </div>
    </div>
  );
}
