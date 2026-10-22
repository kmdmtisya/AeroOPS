import { FlaskConical, ShieldAlert } from "lucide-react";

const DEV_AUTH_BYPASS_ENABLED = import.meta.env.VITE_DEV_AUTH_BYPASS === "true";
const FLIGHTAWARE_ENABLED = import.meta.env.VITE_FLIGHTAWARE_ENABLED === "true";
const FLIGHTRADAR24_FEED_ENABLED = import.meta.env.VITE_FLIGHTRADAR24_FEED_ENABLED === "true";

/** Flight data in this environment may come from either SimulatedFeedScheduler (fully
 * synthetic) or, when explicitly enabled, com.aeroops.feed.opensky (real public ADS-B
 * tracking data for the configured pilot airport — see
 * docs/AEROOPS_EXECUTION_PLAN_PHASE6.md Step 6.7 for its real limitations: no scheduled
 * times, "yesterday or earlier" only, never same-day/live). Neither is a connected,
 * approved operational partner feed. Stand, turnaround and incident data are always
 * synthetic regardless of which flight feed is active — neither source has any concept
 * of those. Each flight's own Source column/field (sourceSystem) is the authoritative,
 * per-record way to tell which feed produced it; this banner is a reminder, not a
 * substitute for checking that field. Must stay visible whenever VITE_DEMO_MODE is true;
 * production mode must never silently fall back to fabricated or unapproved data. */
export function DemoBanner() {
  if (
    !DEV_AUTH_BYPASS_ENABLED &&
    import.meta.env.VITE_DEMO_MODE !== "true" &&
    !FLIGHTAWARE_ENABLED &&
    !FLIGHTRADAR24_FEED_ENABLED
  )
    return null;

  return (
    <>
      {DEV_AUTH_BYPASS_ENABLED && (
        <div className="flex items-center justify-center gap-2 bg-critical px-3 py-1 text-xs font-medium text-white">
          <ShieldAlert size={14} />
          Real Keycloak login is BYPASSED (dev only) — see docs/AEROOPS_EXECUTION_PLAN_PHASE6.md Step 6.6
          to re-enable it.
        </div>
      )}
      {import.meta.env.VITE_DEMO_MODE === "true" && (
        <div className="flex items-center justify-center gap-2 bg-warning px-3 py-1 text-xs font-medium text-black">
          <FlaskConical size={14} />
          Demo environment — not a connected, approved operational feed. See each flight&apos;s Source
          field for data provenance; stand, turnaround and incident data are always simulated.
        </div>
      )}
      {FLIGHTAWARE_ENABLED && (
        <div className="flex items-center justify-center gap-2 bg-warning px-3 py-1 text-xs font-medium text-black">
          <FlaskConical size={14} />
          FlightAware AeroAPI integration is enabled — its airline/aircraft/gate/terminal field
          mapping is a best-effort hypothesis, not yet verified against a real response. See
          docs/AEROOPS_EXECUTION_PLAN_PHASE7.md.
        </div>
      )}
      {FLIGHTRADAR24_FEED_ENABLED && (
        <div className="flex items-center justify-center gap-2 bg-warning px-3 py-1 text-xs font-medium text-black">
          <FlaskConical size={14} />
          Flightradar24 flight-feed integration is enabled — the configured token is Sandbox-tier,
          so every flight it adds (source FLIGHTRADAR24) is the same fixed example aircraft, not
          real DXB traffic, and it has no gate/terminal data at all. See
          docs/AEROOPS_EXECUTION_PLAN_PHASE9.md.
        </div>
      )}
    </>
  );
}
