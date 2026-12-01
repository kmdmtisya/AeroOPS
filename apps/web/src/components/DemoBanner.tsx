import { FlaskConical, ShieldAlert } from "lucide-react";

const DEV_AUTH_BYPASS_ENABLED = import.meta.env.VITE_DEV_AUTH_BYPASS === "true";
const FLIGHTAWARE_ENABLED = import.meta.env.VITE_FLIGHTAWARE_ENABLED === "true";

/** Each flight's own Source column/field (sourceSystem) is the authoritative,
 * per-record way to tell which feed produced it; this banner is not a substitute
 * for checking that field. */
export function DemoBanner() {
  if (!DEV_AUTH_BYPASS_ENABLED && !FLIGHTAWARE_ENABLED) return null;

  return (
    <>
      {DEV_AUTH_BYPASS_ENABLED && (
        <div className="flex items-center justify-center gap-2 bg-critical px-3 py-1 text-xs font-medium text-white">
          <ShieldAlert size={14} />
          Real Keycloak login is BYPASSED (dev only) — see docs/AEROOPS_EXECUTION_PLAN_PHASE6.md Step 6.6
          to re-enable it.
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
    </>
  );
}
