import { useMemo } from "react";
import { Link } from "react-router-dom";
import type { FlightView, StandAssignmentView, StandView } from "../types";
import { useTimeDisplay } from "../timeDisplay";

const HOUR_WIDTH_PX = 48;
const ROW_HEIGHT_PX = 40;

/** Hand-built hours-of-day Gantt-style timeline — one lane per stand, bars positioned
 * by each assignment's window relative to the selected day's 00:00–24:00 range (in the
 * airport's active display timezone/UTC, matching the rest of the page's rendering). */
export function StandTimeline({
  stands,
  assignments,
  dayStart,
  flights = [],
}: {
  stands: StandView[];
  assignments: StandAssignmentView[];
  dayStart: Date;
  flights?: FlightView[];
}) {
  const { showUtc } = useTimeDisplay();
  const flightLabel = (flightLegId: string) => {
    const flight = flights.find((f) => f.id === flightLegId);
    return flight ? `${flight.carrier}${flight.flightNumber}` : flightLegId.slice(0, 8);
  };
  const dayStartMs = dayStart.getTime();
  const dayEndMs = dayStartMs + 24 * 60 * 60 * 1000;

  const byStand = useMemo(() => {
    const map = new Map<string, StandAssignmentView[]>();
    for (const a of assignments) {
      if (a.status !== "ACTIVE") continue;
      map.set(a.standId, [...(map.get(a.standId) ?? []), a]);
    }
    return map;
  }, [assignments]);

  const sortedStands = useMemo(() => [...stands].sort((a, b) => a.code.localeCompare(b.code)), [stands]);

  function overlapsAnother(standAssignments: StandAssignmentView[], a: StandAssignmentView): boolean {
    return standAssignments.some(
      (other) => other.id !== a.id && new Date(other.windowStart) < new Date(a.windowEnd) && new Date(other.windowEnd) > new Date(a.windowStart)
    );
  }

  return (
    <div className="overflow-x-auto rounded-xl border border-border bg-surface-raised shadow-card dark:shadow-card-dark scroll-thin">
      <div style={{ minWidth: 24 * HOUR_WIDTH_PX + 96 }}>
        <div className="flex border-b border-border bg-surface-sunken text-[11px] text-ink-faint">
          <div style={{ width: 96 }} className="shrink-0 px-2 py-1">
            Stand
          </div>
          {Array.from({ length: 24 }, (_, h) => (
            <div key={h} style={{ width: HOUR_WIDTH_PX }} className="shrink-0 border-l border-border px-1 py-1">
              {String(h).padStart(2, "0")}
            </div>
          ))}
        </div>
        {sortedStands.map((stand) => {
          const standAssignments = byStand.get(stand.id) ?? [];
          return (
            <div key={stand.id} className="relative flex border-b border-border last:border-0" style={{ height: ROW_HEIGHT_PX }}>
              <div style={{ width: 96 }} className="shrink-0 truncate px-2 py-2 text-sm font-medium text-ink">
                {stand.code}
              </div>
              <div className="relative flex-1" style={{ height: ROW_HEIGHT_PX }}>
                {standAssignments.map((a) => {
                  const start = Math.max(new Date(a.windowStart).getTime(), dayStartMs);
                  const end = Math.min(new Date(a.windowEnd).getTime(), dayEndMs);
                  if (end <= start) return null;
                  const left = ((start - dayStartMs) / (60 * 60 * 1000)) * HOUR_WIDTH_PX;
                  const width = Math.max(((end - start) / (60 * 60 * 1000)) * HOUR_WIDTH_PX, 4);
                  const conflicting = overlapsAnother(standAssignments, a);
                  return (
                    <Link
                      key={a.id}
                      to={`/flights/${a.flightLegId}`}
                      title={`Flight ${flightLabel(a.flightLegId)} — ${a.windowStart} to ${a.windowEnd}${
                        conflicting ? " — overlapping assignment" : ""
                      }`}
                      style={{ left, width, top: 4, height: ROW_HEIGHT_PX - 8 }}
                      className={`absolute flex items-center overflow-hidden rounded px-1 text-[11px] font-medium text-white ${
                        conflicting ? "bg-critical" : "bg-accent"
                      }`}
                    >
                      {flightLabel(a.flightLegId)}
                    </Link>
                  );
                })}
              </div>
            </div>
          );
        })}
        {sortedStands.length === 0 && (
          <p className="px-3 py-6 text-center text-sm text-ink-faint">No stands configured for this airport.</p>
        )}
      </div>
      <p className="border-t border-border px-3 py-1.5 text-[11px] text-ink-faint">
        Times shown in {showUtc ? "UTC" : "the airport's local timezone"}. Red bars indicate overlapping
        assignments for the same stand.
      </p>
    </div>
  );
}
