import { useState } from "react";
import { Navigate } from "react-router-dom";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { AlertTriangle, RefreshCw, ShieldX } from "lucide-react";
import { fetchAirport, fetchFlightAwareStatus, triggerFlightAwareSync } from "../api";
import { canAdmin, rolesFromAccessToken, useAuth } from "../auth";
import { useTimeDisplay } from "../timeDisplay";
import { LoadingState, ErrorState } from "../components/QueryState";
import { Badge } from "../components/Badge";

const SYNC_COOLDOWN_MS = 60_000;

export default function Administration() {
  const auth = useAuth();
  const roles = rolesFromAccessToken(auth.user?.access_token);
  const queryClient = useQueryClient();
  const { formatDateTime } = useTimeDisplay();
  const airportQuery = useQuery({ queryKey: ["airport"], queryFn: fetchAirport });
  const flightAwareStatusQuery = useQuery({
    queryKey: ["admin", "flightaware-status"],
    queryFn: fetchFlightAwareStatus,
    refetchInterval: 15_000,
  });
  const [lastManualSyncAt, setLastManualSyncAt] = useState<number | null>(null);
  const [syncError, setSyncError] = useState<string | null>(null);
  const syncMutation = useMutation({
    mutationFn: triggerFlightAwareSync,
    onMutate: () => setSyncError(null),
    onError: (err) => setSyncError((err as Error).message),
    onSuccess: () => {
      setLastManualSyncAt(Date.now());
      queryClient.invalidateQueries({ queryKey: ["admin", "flightaware-status"] });
    },
  });
  const cooldownRemainingMs = lastManualSyncAt ? lastManualSyncAt + SYNC_COOLDOWN_MS - Date.now() : 0;
  const inCooldown = cooldownRemainingMs > 0;

  if (!canAdmin(roles)) {
    return <Navigate to="/overview" replace />;
  }

  if (airportQuery.isLoading) return <LoadingState label="Loading administration…" />;
  if (airportQuery.error) return <ErrorState message={`Could not load airport info: ${(airportQuery.error as Error).message}`} />;

  const airport = airportQuery.data!;

  return (
    <section className="max-w-2xl space-y-4">
      <h1 className="text-xl font-semibold text-ink">Administration</h1>

      <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
        <h2 className="mb-2 text-sm font-semibold text-ink">Airport / tenant</h2>
        <dl className="grid grid-cols-2 gap-2 text-sm">
          <dt className="text-ink-faint">Name</dt>
          <dd className="text-ink">{airport.name}</dd>
          <dt className="text-ink-faint">ICAO / IATA</dt>
          <dd className="text-ink">{airport.icaoCode ?? "—"} / {airport.iataCode ?? "—"}</dd>
          <dt className="text-ink-faint">Timezone</dt>
          <dd className="text-ink">{airport.timezone}</dd>
          <dt className="text-ink-faint">Tenant ID</dt>
          <dd className="text-ink">{airport.id}</dd>
        </dl>
      </div>

      <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
        <div className="mb-2 flex items-center justify-between">
          <h2 className="text-sm font-semibold text-ink">Flight data provider — FlightAware AeroAPI</h2>
          {flightAwareStatusQuery.data && (
            <Badge tone={flightAwareStatusQuery.data.enabled ? "success" : "neutral"}>
              {flightAwareStatusQuery.data.enabled ? "Enabled" : "Disabled"}
            </Badge>
          )}
        </div>

        {flightAwareStatusQuery.isLoading && <LoadingState label="Loading provider status…" />}
        {flightAwareStatusQuery.error && (
          <ErrorState message={`Could not load provider status: ${(flightAwareStatusQuery.error as Error).message}`} />
        )}

        {flightAwareStatusQuery.data && (
          <>
            {flightAwareStatusQuery.data.enabled && (
              <div className="mb-3 flex items-start gap-2 rounded-lg border border-warning/40 bg-warning-soft px-3 py-2 text-xs text-warning">
                <AlertTriangle size={14} className="mt-0.5 shrink-0" />
                This field mapping is a best-effort hypothesis against FlightAware AeroAPI's public
                documentation and is not yet verified against a real response — see
                docs/AEROOPS_EXECUTION_PLAN_PHASE7.md.
              </div>
            )}
            <dl className="grid grid-cols-2 gap-2 text-sm">
              <dt className="text-ink-faint">Airport</dt>
              <dd className="text-ink">{flightAwareStatusQuery.data.airportIcao}</dd>
              <dt className="text-ink-faint">Credentials configured</dt>
              <dd className="text-ink">{flightAwareStatusQuery.data.hasCredentials ? "Yes" : "No"}</dd>
              <dt className="text-ink-faint">Poll interval</dt>
              <dd className="text-ink">{Math.round(flightAwareStatusQuery.data.pollIntervalMs / 60_000)} min</dd>
              <dt className="text-ink-faint">Import window</dt>
              <dd className="text-ink">±{flightAwareStatusQuery.data.importWindowHours}h</dd>
              <dt className="text-ink-faint">Last successful sync</dt>
              <dd className="text-ink">
                {flightAwareStatusQuery.data.lastSuccessfulSyncAt
                  ? formatDateTime(flightAwareStatusQuery.data.lastSuccessfulSyncAt)
                  : "Never"}
              </dd>
              <dt className="text-ink-faint">Sync in progress</dt>
              <dd className="text-ink">{flightAwareStatusQuery.data.syncInProgress ? "Yes" : "No"}</dd>
              {flightAwareStatusQuery.data.lastErrorMessage && (
                <>
                  <dt className="text-ink-faint">Last error</dt>
                  <dd className="text-critical">{flightAwareStatusQuery.data.lastErrorMessage}</dd>
                </>
              )}
            </dl>

            {syncError && <p className="mt-3 text-sm text-critical">Sync failed: {syncError}</p>}

            <button
              disabled={
                !flightAwareStatusQuery.data.enabled ||
                !flightAwareStatusQuery.data.hasCredentials ||
                syncMutation.isPending ||
                inCooldown
              }
              onClick={() => syncMutation.mutate()}
              className="mt-3 inline-flex items-center gap-1 rounded-lg bg-accent px-3 py-1.5 text-sm font-medium text-white hover:bg-accent-strong disabled:opacity-50"
            >
              <RefreshCw size={14} /> Sync now
              {inCooldown && ` (wait ${Math.ceil(cooldownRemainingMs / 1000)}s)`}
            </button>
          </>
        )}
      </div>

      <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
        <h2 className="mb-2 text-sm font-semibold text-ink">Your access</h2>
        <p className="text-sm text-ink-muted">Roles: {roles.join(", ") || "none"}</p>
      </div>

      <div className="flex items-start gap-3 rounded-xl border border-dashed border-border p-4 text-sm text-ink-faint">
        <ShieldX size={18} className="mt-0.5 shrink-0" />
        <p>
          Turnaround-template and risk-threshold configuration are not yet exposed via API — they are
          set in the backend's <code className="font-mono">application.yml</code> today. This page does not offer
          a configuration form for them to avoid presenting a control that doesn't actually take effect.
        </p>
      </div>
    </section>
  );
}
