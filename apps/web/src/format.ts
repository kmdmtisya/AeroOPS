export function formatTime(value: string | null): string {
  if (!value) return "—";
  return new Date(value).toISOString().slice(11, 16) + "Z";
}

export function formatDateTime(value: string | null): string {
  if (!value) return "—";
  return new Date(value).toISOString().replace("T", " ").slice(0, 16) + "Z";
}

/**
 * Local-time counterparts of formatTime/formatDateTime, parameterized by an IANA
 * timezone (the airport's own, from GET /v1/airport) rather than the viewer's host
 * timezone — storage stays UTC (see FlightLeg's Instant columns), only rendering
 * changes. Intl.DateTimeFormat resolves DST transitions correctly for any zone, so
 * this doesn't need the manual-offset arithmetic that caused DST bugs elsewhere.
 */
export function formatTimeInZone(value: string | null, timeZone: string): string {
  if (!value) return "—";
  return new Intl.DateTimeFormat("en-GB", {
    timeZone,
    hour: "2-digit",
    minute: "2-digit",
    hourCycle: "h23",
  }).format(new Date(value));
}

export function formatDateTimeInZone(value: string | null, timeZone: string): string {
  if (!value) return "—";
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
    hourCycle: "h23",
  }).formatToParts(new Date(value));
  const get = (type: string) => parts.find((p) => p.type === type)?.value ?? "";
  return `${get("year")}-${get("month")}-${get("day")} ${get("hour")}:${get("minute")}`;
}

/** A flight's data is "stale" once its updatedAt is older than this — surfaced as a banner
 * per docs/AEROOPS_EXECUTION_PLAN_PHASE4.md Step 4.4 (roadmap: "suppress confident
 * recommendations when stale"). No backend change needed — sourceSystem/updatedAt already
 * exist on FlightView; this is pure client-side derived state. */
export const STALENESS_THRESHOLD_MS = 5 * 60 * 1000;

export function isStale(updatedAt: string, thresholdMs: number = STALENESS_THRESHOLD_MS): boolean {
  return Date.now() - new Date(updatedAt).getTime() > thresholdMs;
}
