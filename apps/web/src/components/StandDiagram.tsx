import { useMemo, useState } from "react";
import { Link } from "react-router-dom";
import { AlertTriangle, X } from "lucide-react";
import type { FlightView, StandAssignmentView, StandView } from "../types";
import { useTimeDisplay } from "../timeDisplay";

interface StandCell {
  stand: StandView;
  assignment: StandAssignmentView | null;
  /** True when this stand has more than one ACTIVE assignment overlapping the board
   * window — the backend only rejects *new* overlaps at creation time (unless
   * overridden), so an existing override can still show as a reactive conflict here. */
  conflicting: boolean;
}

const COLUMNS = 4;

function cellTone(cell: StandCell): string {
  if (cell.conflicting) return "border-critical bg-critical-soft";
  if (!cell.assignment) return "border-border bg-surface-sunken";
  return "border-accent/40 bg-accent-soft";
}

/** Stand.terminal is a free-text label (e.g. "1 - Concourse D", "3 - Concourse B, remote") —
 * not a structured field, since no such structure exists in this schema (see Stand.java).
 * Grouping tiles by terminal means parsing the leading number off that label, on a
 * best-effort basis: a stand whose terminal doesn't start with "<number> -" (or has none at
 * all) falls into a single "Other" group rather than being dropped. */
function terminalGroupKey(terminal: string | null): string {
  if (!terminal) return "";
  const match = terminal.match(/^(\S+)\s*-/);
  return match ? match[1] : terminal;
}

function terminalGroupLabel(groupKey: string): string {
  return groupKey ? `Terminal ${groupKey}` : "Other stands";
}

export function StandDiagram({
  stands,
  assignments,
  flights = [],
  onSelect,
}: {
  stands: StandView[];
  assignments: StandAssignmentView[];
  flights?: FlightView[];
  onSelect?: (standId: string) => void;
}) {
  const [selected, setSelected] = useState<StandCell | null>(null);
  const { formatTime } = useTimeDisplay();
  const flightLabel = (flightLegId: string) => {
    const flight = flights.find((f) => f.id === flightLegId);
    return flight ? `${flight.carrier}${flight.flightNumber}` : flightLegId.slice(0, 8);
  };
  // aircraftType is only ever populated for flights sourced from the FlightAware adapter
  // (see docs/AEROOPS_EXECUTION_PLAN_PHASE7.md) — the simulated feed and OpenSky have no
  // such field, so most flights still show the honest "not provided by source" fallback.
  const aircraftTypeLabel = (flightLegId: string) => {
    const flight = flights.find((f) => f.id === flightLegId);
    return flight?.aircraftType ?? "not provided by source";
  };

  const cells: StandCell[] = useMemo(() => {
    const byStand = new Map<string, StandAssignmentView[]>();
    for (const a of assignments) {
      if (a.status !== "ACTIVE") continue;
      byStand.set(a.standId, [...(byStand.get(a.standId) ?? []), a]);
    }
    return stands
      .slice()
      .sort((a, b) => a.code.localeCompare(b.code))
      .map((stand) => {
        const standAssignments = byStand.get(stand.id) ?? [];
        return {
          stand,
          assignment: standAssignments[0] ?? null,
          conflicting: standAssignments.length > 1,
        };
      });
  }, [stands, assignments]);

  const terminalGroups = useMemo(() => {
    const groups = new Map<string, StandCell[]>();
    for (const cell of cells) {
      const key = terminalGroupKey(cell.stand.terminal);
      groups.set(key, [...(groups.get(key) ?? []), cell]);
    }
    // Numeric-aware sort so "Terminal 2" sorts before "Terminal 10" (not that DXB has 10
    // terminals, but this is a general-purpose component, not DXB-specific code).
    return Array.from(groups.entries()).sort(([a], [b]) =>
      a === "" ? 1 : b === "" ? -1 : a.localeCompare(b, undefined, { numeric: true })
    );
  }, [cells]);

  if (stands.length === 0) {
    return <p className="py-6 text-center text-sm text-ink-faint">No stands configured for this airport.</p>;
  }

  return (
    <div>
      <p className="mb-3 text-xs italic text-ink-faint">
        Schematic layout — stand positions are not geographically accurate. No airport layout
        configuration is available for this tenant.
      </p>
      <div className="flex flex-col gap-4">
        {terminalGroups.map(([groupKey, groupCells]) => (
          <div key={groupKey || "other"} className="rounded-xl border border-border bg-surface p-3">
            <h3 className="mb-3 text-sm font-semibold text-ink">
              {terminalGroupLabel(groupKey)}
              <span className="ml-2 text-xs font-normal text-ink-faint">
                {groupCells.length} stand{groupCells.length === 1 ? "" : "s"}
              </span>
            </h3>
            <div
              className="grid gap-2"
              style={{ gridTemplateColumns: `repeat(${Math.min(COLUMNS, groupCells.length)}, minmax(0, 1fr))` }}
            >
              {groupCells.map((cell) => (
                <button
                  key={cell.stand.id}
                  onClick={() => {
                    setSelected(cell);
                    onSelect?.(cell.stand.id);
                  }}
                  className={`flex flex-col items-start gap-1 rounded-lg border-2 p-3 text-left transition-colors motion-reduce:transition-none hover:brightness-95 ${cellTone(
                    cell
                  )}`}
                >
                  <div className="flex w-full items-center justify-between">
                    <span className="font-semibold text-ink">{cell.stand.code}</span>
                    {cell.conflicting && <AlertTriangle size={14} className="text-critical" aria-label="Conflict" />}
                  </div>
                  {cell.stand.terminal && <span className="text-xs text-ink-faint">Terminal {cell.stand.terminal}</span>}
                  {cell.assignment ? (
                    <>
                      <span className="text-sm font-medium text-accent-strong">
                        Flight {flightLabel(cell.assignment.flightLegId)}
                      </span>
                      <span className="text-xs text-ink-faint">
                        {formatTime(cell.assignment.windowStart)} – {formatTime(cell.assignment.windowEnd)}
                      </span>
                      <span className="text-xs text-ink-faint">Aircraft type — {aircraftTypeLabel(cell.assignment.flightLegId)}</span>
                    </>
                  ) : (
                    <span className="text-xs text-ink-faint">Vacant</span>
                  )}
                </button>
              ))}
            </div>
          </div>
        ))}
      </div>

      {selected && (
        <div
          className="fixed inset-0 z-30 flex items-center justify-center bg-black/40 p-4"
          role="dialog"
          aria-modal="true"
          onClick={() => setSelected(null)}
        >
          <div
            className="w-full max-w-sm rounded-xl bg-surface-raised p-5 shadow-card dark:shadow-card-dark"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="mb-3 flex items-center justify-between">
              <h3 className="text-lg font-semibold text-ink">Stand {selected.stand.code}</h3>
              <button onClick={() => setSelected(null)} aria-label="Close" className="text-ink-faint hover:text-ink">
                <X size={18} />
              </button>
            </div>
            {selected.stand.terminal && (
              <p className="text-sm text-ink-muted">Terminal {selected.stand.terminal}</p>
            )}
            {selected.assignment ? (
              <div className="mt-2 space-y-1 text-sm">
                <p className="text-ink-muted">
                  Window: {formatTime(selected.assignment.windowStart)} – {formatTime(selected.assignment.windowEnd)}
                </p>
                <p className="text-ink-muted">Status: {selected.assignment.status}</p>
                {selected.assignment.override && <p className="text-warning">Force-assigned (override)</p>}
                {selected.conflicting && (
                  <p className="flex items-center gap-1 text-critical">
                    <AlertTriangle size={14} /> Overlapping assignments detected for this stand.
                  </p>
                )}
                <Link
                  to={`/flights/${selected.assignment.flightLegId}`}
                  className="mt-2 inline-block text-sm font-medium text-accent hover:underline"
                >
                  View flight →
                </Link>
              </div>
            ) : (
              <p className="mt-2 text-sm text-ink-faint">No active assignment.</p>
            )}
          </div>
        </div>
      )}
    </div>
  );
}
