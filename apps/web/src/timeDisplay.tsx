import { createContext, useContext, useMemo, useState, type ReactNode } from "react";
import { formatDateTime, formatDateTimeInZone, formatTime, formatTimeInZone } from "./format";

const STORAGE_KEY = "aeroops-show-utc";

function readStoredShowUtc(): boolean {
  try {
    return localStorage.getItem(STORAGE_KEY) === "true";
  } catch {
    return false;
  }
}

interface TimeDisplayContextValue {
  /** The airport's own IANA timezone (from GET /v1/airport), or null until loaded. */
  airportTimeZone: string | null;
  showUtc: boolean;
  toggleShowUtc: () => void;
  formatTime: (value: string | null) => string;
  formatDateTime: (value: string | null) => string;
  /** Label to show next to rendered times, e.g. "Africa/Johannesburg" or "UTC". */
  activeZoneLabel: string;
}

const TimeDisplayContext = createContext<TimeDisplayContextValue | null>(null);

export function TimeDisplayProvider({
  airportTimeZone,
  children,
}: {
  airportTimeZone: string | null;
  children: ReactNode;
}) {
  const [showUtc, setShowUtc] = useState(readStoredShowUtc);

  const value = useMemo<TimeDisplayContextValue>(() => {
    const useLocal = !showUtc && !!airportTimeZone;
    return {
      airportTimeZone,
      showUtc,
      toggleShowUtc: () => {
        setShowUtc((prev) => {
          const next = !prev;
          try {
            localStorage.setItem(STORAGE_KEY, String(next));
          } catch {
            // best-effort persistence only
          }
          return next;
        });
      },
      formatTime: (value) => (useLocal ? formatTimeInZone(value, airportTimeZone!) : formatTime(value)),
      formatDateTime: (value) => (useLocal ? formatDateTimeInZone(value, airportTimeZone!) : formatDateTime(value)),
      activeZoneLabel: useLocal ? airportTimeZone! : "UTC",
    };
  }, [airportTimeZone, showUtc]);

  return <TimeDisplayContext.Provider value={value}>{children}</TimeDisplayContext.Provider>;
}

export function useTimeDisplay(): TimeDisplayContextValue {
  const ctx = useContext(TimeDisplayContext);
  if (!ctx) throw new Error("useTimeDisplay must be used within a TimeDisplayProvider");
  return ctx;
}
