import { createContext, useContext, useMemo, useState, type ReactNode } from "react";

const STORAGE_KEY = "aeroops-poll-interval-ms";

export const POLLING_OPTIONS = [
  { label: "10s", value: 10_000 },
  { label: "30s", value: 30_000 },
  { label: "60s", value: 60_000 },
  { label: "Off", value: 0 },
] as const;

/** Module-level mutable value so the QueryClient's `refetchInterval` (a function
 * evaluated per-query, not re-created per render) can read the current setting
 * without the whole QueryClient being torn down and rebuilt when it changes. */
let currentIntervalMs = 10_000;

export function getPollingIntervalMs(): number | false {
  return currentIntervalMs > 0 ? currentIntervalMs : false;
}

function readStoredIntervalMs(): number {
  try {
    const stored = Number(localStorage.getItem(STORAGE_KEY));
    if (POLLING_OPTIONS.some((opt) => opt.value === stored)) return stored;
  } catch {
    // fall through to default
  }
  return 10_000;
}

currentIntervalMs = readStoredIntervalMs();

interface PollingContextValue {
  intervalMs: number;
  setIntervalMs: (ms: number) => void;
}

const PollingContext = createContext<PollingContextValue | null>(null);

export function PollingProvider({ children }: { children: ReactNode }) {
  const [intervalMs, setIntervalMsState] = useState(currentIntervalMs);

  const value = useMemo<PollingContextValue>(
    () => ({
      intervalMs,
      setIntervalMs: (ms) => {
        currentIntervalMs = ms;
        setIntervalMsState(ms);
        try {
          localStorage.setItem(STORAGE_KEY, String(ms));
        } catch {
          // best-effort persistence only
        }
      },
    }),
    [intervalMs]
  );

  return <PollingContext.Provider value={value}>{children}</PollingContext.Provider>;
}

export function usePolling(): PollingContextValue {
  const ctx = useContext(PollingContext);
  if (!ctx) throw new Error("usePolling must be used within a PollingProvider");
  return ctx;
}
