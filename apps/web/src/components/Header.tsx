import { useEffect, useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import { useQuery } from "@tanstack/react-query";
import { Bell, LogOut, Menu, Monitor, Moon, Search, Sun, Wifi, WifiOff } from "lucide-react";
import { fetchFlights } from "../api";
import { rolesFromAccessToken, useAuth } from "../auth";
import { useTheme } from "../theme";
import { useTimeDisplay } from "../timeDisplay";
import { usePolling, POLLING_OPTIONS } from "../polling";
import type { FlightView } from "../types";

function AirportClock({ timeZone, label }: { timeZone: string | null; label: string }) {
  const [now, setNow] = useState(() => new Date());

  useEffect(() => {
    const id = setInterval(() => setNow(new Date()), 1000);
    return () => clearInterval(id);
  }, []);

  const formatted = timeZone
    ? new Intl.DateTimeFormat("en-GB", { timeZone, hour: "2-digit", minute: "2-digit", second: "2-digit", hourCycle: "h23" }).format(now)
    : "—:—:—";

  return (
    <div className="hidden flex-col items-end leading-tight sm:flex">
      <span className="font-mono text-sm text-ink">{formatted}</span>
      <span className="text-[11px] text-ink-faint">{label}</span>
    </div>
  );
}

function GlobalFlightSearch({ flights }: { flights: FlightView[] | undefined }) {
  const [query, setQuery] = useState("");
  const [open, setOpen] = useState(false);
  const navigate = useNavigate();
  const containerRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    function onClickOutside(e: MouseEvent) {
      if (containerRef.current && !containerRef.current.contains(e.target as Node)) setOpen(false);
    }
    document.addEventListener("mousedown", onClickOutside);
    return () => document.removeEventListener("mousedown", onClickOutside);
  }, []);

  const matches = (flights ?? [])
    .filter((f) => {
      if (!query.trim()) return false;
      const q = query.toLowerCase();
      return (
        `${f.carrier}${f.flightNumber}`.toLowerCase().includes(q) ||
        f.origin.toLowerCase().includes(q) ||
        f.destination.toLowerCase().includes(q)
      );
    })
    .slice(0, 8);

  return (
    <div ref={containerRef} className="relative hidden md:block">
      <div className="flex items-center gap-2 rounded-lg border border-border bg-surface px-3 py-1.5">
        <Search size={14} className="text-ink-faint" />
        <input
          value={query}
          onChange={(e) => {
            setQuery(e.target.value);
            setOpen(true);
          }}
          onFocus={() => setOpen(true)}
          placeholder="Search flight, route…"
          aria-label="Global flight search"
          className="w-48 bg-transparent text-sm text-ink placeholder:text-ink-faint focus:outline-none"
        />
      </div>
      {open && query.trim() && (
        <div className="absolute left-0 top-full z-20 mt-1 w-72 overflow-hidden rounded-lg border border-border bg-surface-raised shadow-card dark:shadow-card-dark">
          {matches.length === 0 ? (
            <p className="px-3 py-2 text-sm text-ink-faint">No matching flights.</p>
          ) : (
            matches.map((f) => (
              <button
                key={f.id}
                className="flex w-full items-center justify-between px-3 py-2 text-left text-sm hover:bg-surface-sunken"
                onClick={() => {
                  navigate(`/flights/${f.id}`);
                  setQuery("");
                  setOpen(false);
                }}
              >
                <span className="font-medium text-ink">
                  {f.carrier}
                  {f.flightNumber}
                </span>
                <span className="text-ink-faint">
                  {f.origin} → {f.destination}
                </span>
              </button>
            ))
          )}
        </div>
      )}
    </div>
  );
}

export function Header({ onToggleSidebar, airportLabel }: { onToggleSidebar: () => void; airportLabel: string }) {
  const auth = useAuth();
  const roles = rolesFromAccessToken(auth.user?.access_token);
  const { theme, resolvedTheme, toggleTheme } = useTheme();
  const { showUtc, toggleShowUtc, airportTimeZone, activeZoneLabel } = useTimeDisplay();
  const { intervalMs, setIntervalMs } = usePolling();

  const flightsQuery = useQuery({ queryKey: ["flights"], queryFn: fetchFlights });
  const connected = !flightsQuery.isError;

  return (
    <header className="flex h-14 items-center justify-between gap-3 border-b border-border bg-surface-raised px-4">
      <div className="flex min-w-0 items-center gap-3">
        <button
          onClick={onToggleSidebar}
          className="shrink-0 rounded-lg p-2 text-ink-muted hover:bg-surface-sunken"
          aria-label="Toggle sidebar"
        >
          <Menu size={18} />
        </button>
        <div className="hidden min-w-0 max-w-[12rem] flex-col justify-center overflow-hidden leading-tight sm:flex lg:max-w-xs">
          <span className="truncate text-sm font-semibold text-ink">{airportLabel}</span>
          <span className="truncate text-[11px] text-ink-faint">Airport Operations Control Centre</span>
        </div>
      </div>

      <GlobalFlightSearch flights={flightsQuery.data} />

      <div className="flex items-center gap-3">
        <button
          onClick={toggleShowUtc}
          className="hidden items-center gap-1 rounded-lg border border-border px-2 py-1 text-xs text-ink-muted hover:bg-surface-sunken md:flex"
          title={airportTimeZone ? `Toggle between ${airportTimeZone} and UTC` : "Airport timezone not yet loaded"}
        >
          {activeZoneLabel}
        </button>
        <AirportClock timeZone={showUtc ? "UTC" : airportTimeZone} label={showUtc ? "UTC" : (airportTimeZone ?? "—")} />

        <select
          value={intervalMs}
          onChange={(e) => setIntervalMs(Number(e.target.value))}
          aria-label="Refresh interval"
          className="hidden rounded-lg border border-border bg-surface px-2 py-1 text-xs text-ink-muted lg:block"
        >
          {POLLING_OPTIONS.map((opt) => (
            <option key={opt.value} value={opt.value}>
              Refresh: {opt.label}
            </option>
          ))}
        </select>

        <span
          className={`hidden items-center gap-1 text-xs sm:flex ${connected ? "text-success" : "text-critical"}`}
          title={connected ? "Connected to AeroOps API" : "Lost connection to AeroOps API"}
        >
          {connected ? <Wifi size={14} /> : <WifiOff size={14} />}
        </span>

        <button
          className="rounded-lg p-2 text-ink-faint opacity-60"
          title="Notifications — no backend alert routing configured yet"
          aria-label="Notifications (not available)"
          disabled
        >
          <Bell size={18} />
        </button>

        <button
          onClick={toggleTheme}
          className="rounded-lg p-2 text-ink-muted hover:bg-surface-sunken"
          aria-label="Cycle theme (light / dark / system)"
          title={`Theme: ${theme}${theme === "system" ? ` (currently ${resolvedTheme})` : ""} — click to change`}
        >
          {theme === "system" ? <Monitor size={18} /> : resolvedTheme === "dark" ? <Sun size={18} /> : <Moon size={18} />}
        </button>

        <div className="flex items-center gap-2 border-l border-border pl-3">
          <div className="hidden text-right leading-tight sm:block">
            <div className="text-sm font-medium text-ink">{auth.user?.profile.preferred_username ?? "signed in"}</div>
            <div className="text-[11px] text-ink-faint">{roles.join(", ") || "no roles"}</div>
          </div>
          <button
            onClick={() => void auth.removeUser()}
            className="rounded-lg p-2 text-ink-muted hover:bg-surface-sunken"
            aria-label="Sign out"
            title="Sign out"
          >
            <LogOut size={18} />
          </button>
        </div>
      </div>
    </header>
  );
}
