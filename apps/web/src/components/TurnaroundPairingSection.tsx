import { Link } from "react-router-dom";
import { Link2, Link2Off, XCircle } from "lucide-react";
import type { FlightView, TurnaroundPairingView } from "../types";
import { useTimeDisplay } from "../timeDisplay";
import { Badge } from "./Badge";

/**
 * The "Turnaround Pairing" section of the Turnaround tab — shows the inbound/outbound
 * flight linked by aircraft registration (see docs/AEROOPS_EXECUTION_PLAN_PHASE7.md §5)
 * with confirm/reject/unlink actions, never auto-applied. Renders nothing beyond a quiet
 * "no pairing" note when there's no proposal at all, so it doesn't crowd a flight that
 * has no FlightAware-sourced registration data.
 */
export function TurnaroundPairingSection({
  pairing,
  pairingRole,
  pairedFlight,
  pairedFlightLoading,
  canMutate,
  actionError,
  onConfirm,
  onReject,
  onUnlink,
  confirmPending,
  rejectPending,
  unlinkPending,
}: {
  pairing: TurnaroundPairingView | undefined;
  pairingRole: "inbound" | "outbound";
  pairedFlight: FlightView | undefined;
  pairedFlightLoading: boolean;
  canMutate: boolean;
  actionError: string | null;
  onConfirm: () => void;
  onReject: () => void;
  onUnlink: () => void;
  confirmPending: boolean;
  rejectPending: boolean;
  unlinkPending: boolean;
}) {
  const { formatTime } = useTimeDisplay();

  if (!pairing) {
    return (
      <div className="rounded-xl border border-dashed border-border bg-surface-raised p-4 text-sm text-ink-faint">
        No turnaround pairing proposed for this flight — a matching inbound/outbound flight by aircraft
        registration hasn't been found yet.
      </div>
    );
  }

  const pairedFlightId = pairingRole === "inbound" ? pairing.outboundFlightId : pairing.inboundFlightId;
  const durationLabel = describeDuration(pairing);

  return (
    <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
      <div className="mb-2 flex items-center justify-between">
        <h2 className="text-sm font-semibold text-ink">Turnaround pairing</h2>
        <PairingStatusBadge status={pairing.status} />
      </div>

      <p className="text-sm text-ink-muted">
        {pairingRole === "inbound" ? "Paired outbound flight" : "Paired inbound flight"} — aircraft{" "}
        <span className="font-medium text-ink">{pairing.aircraftRegistration}</span> at {pairing.airportIcao}
      </p>

      <p className="mt-1 text-sm">
        {pairedFlightLoading && <span className="text-ink-faint">Loading paired flight…</span>}
        {!pairedFlightLoading && pairedFlight && (
          <Link to={`/flights/${pairedFlightId}`} className="font-medium text-accent hover:underline">
            {pairedFlight.carrier}
            {pairedFlight.flightNumber} — {pairedFlight.origin} → {pairedFlight.destination}
          </Link>
        )}
        {!pairedFlightLoading && !pairedFlight && <span className="text-ink-faint">Paired flight unavailable.</span>}
      </p>

      <div className="mt-3 grid grid-cols-2 gap-y-2 text-sm sm:grid-cols-3">
        <div>
          <dt className="text-xs uppercase tracking-wide text-ink-faint">Actual turnaround</dt>
          <dd className={durationLabel.available ? "text-ink" : "text-ink-faint"}>{durationLabel.text}</dd>
        </div>
        {pairing.status === "CONFIRMED" && (
          <div>
            <dt className="text-xs uppercase tracking-wide text-ink-faint">Confirmed</dt>
            <dd className="text-ink">
              {pairing.confirmedBy ?? "—"} · {formatTime(pairing.confirmedAt)}
            </dd>
          </div>
        )}
      </div>

      {actionError && (
        <p className="mt-3 text-sm text-critical">Could not update pairing: {actionError}</p>
      )}

      {canMutate && pairing.status === "PROPOSED" && (
        <div className="mt-4 flex gap-2">
          <button
            disabled={confirmPending}
            onClick={onConfirm}
            className="inline-flex items-center gap-1 rounded-lg bg-accent px-3 py-1.5 text-sm font-medium text-white hover:bg-accent-strong disabled:opacity-50"
          >
            <Link2 size={14} /> Confirm pairing
          </button>
          <button
            disabled={rejectPending}
            onClick={onReject}
            className="inline-flex items-center gap-1 rounded-lg border border-border px-3 py-1.5 text-sm font-medium text-ink-muted hover:bg-surface-sunken disabled:opacity-50"
          >
            <XCircle size={14} /> Reject
          </button>
        </div>
      )}
      {canMutate && pairing.status === "CONFIRMED" && (
        <div className="mt-4">
          <button
            disabled={unlinkPending}
            onClick={onUnlink}
            className="inline-flex items-center gap-1 rounded-lg border border-border px-3 py-1.5 text-sm font-medium text-ink-muted hover:bg-surface-sunken disabled:opacity-50"
          >
            <Link2Off size={14} /> Unlink
          </button>
        </div>
      )}
    </div>
  );
}

function PairingStatusBadge({ status }: { status: TurnaroundPairingView["status"] }) {
  const tone =
    status === "CONFIRMED" ? "success" : status === "REJECTED" || status === "UNLINKED" ? "critical" : "warning";
  return <Badge tone={tone}>{status}</Badge>;
}

// unavailableReason (from the API) already carries its own "Needs confirmation —"/
// descriptive framing — see TurnaroundPairingController.toView — so it's rendered as-is.
function describeDuration(pairing: TurnaroundPairingView): { text: string; available: boolean } {
  if (pairing.actualDurationMinutes != null) {
    const hours = Math.floor(pairing.actualDurationMinutes / 60);
    const minutes = pairing.actualDurationMinutes % 60;
    return { text: hours > 0 ? `${hours}h ${minutes}m` : `${minutes}m`, available: true };
  }
  return { text: pairing.unavailableReason ?? "Unavailable — awaiting both actual times.", available: false };
}
