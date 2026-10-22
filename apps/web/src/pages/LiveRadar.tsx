import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { AlertTriangle } from "lucide-react";
import { fetchLivePositions } from "../api";
import { usePolling } from "../polling";
import { useTimeDisplay } from "../timeDisplay";
import { ErrorState, LoadingState, EmptyState } from "../components/QueryState";
import { RadarPlot } from "../components/RadarPlot";

function detailRow(label: string, value: string) {
  return (
    <div>
      <dt className="text-xs uppercase tracking-wide text-ink-faint">{label}</dt>
      <dd className="text-sm text-ink">{value}</dd>
    </div>
  );
}

export default function LiveRadar() {
  const { intervalMs } = usePolling();
  const { formatDateTime } = useTimeDisplay();
  const [selectedId, setSelectedId] = useState<string | null>(null);

  const query = useQuery({
    queryKey: ["live-positions"],
    queryFn: fetchLivePositions,
    refetchInterval: intervalMs || false,
  });

  if (query.isLoading) return <LoadingState label="Loading live positions…" />;
  if (query.error) {
    return <ErrorState message={`Could not load live positions: ${(query.error as Error).message}`} />;
  }

  const data = query.data;
  if (!data) return null;

  if (!data.enabled || !data.hasCredentials) {
    return (
      <section className="space-y-4">
        <h1 className="text-xl font-semibold text-ink">Live Aircraft Radar</h1>
        <EmptyState
          message={
            !data.enabled
              ? "The Flightradar24 live-position feed is disabled for this environment."
              : "The Flightradar24 feed is enabled but has no API token configured."
          }
        />
      </section>
    );
  }

  const selected = data.positions.find((p) => p.id === selectedId) ?? null;

  return (
    <section className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h1 className="text-xl font-semibold text-ink">Live Aircraft Radar</h1>
        <p className="text-xs text-ink-faint">
          {data.positions.length} aircraft · updated{" "}
          {data.fetchedAt ? formatDateTime(data.fetchedAt) : "—"}
        </p>
      </div>

      <div
        role="alert"
        className="flex items-start gap-2 rounded-lg border border-warning/40 bg-warning-soft px-4 py-3 text-sm text-warning"
      >
        <AlertTriangle size={16} className="mt-0.5 shrink-0" />
        <span>
          Positions come from Flightradar24&apos;s <strong>Sandbox</strong> API tier, which returns a
          fixed set of example aircraft regardless of location — this is <strong>not</strong> real DXB
          traffic. Upgrade to a paid Flightradar24 live-data plan to see real positions here. See
          docs/AEROOPS_EXECUTION_PLAN_PHASE9.md.
        </span>
      </div>

      {data.positions.length === 0 ? (
        <EmptyState message="No aircraft positions returned." />
      ) : (
        <div className="grid gap-4 lg:grid-cols-[1fr_320px]">
          <RadarPlot
            positions={data.positions}
            bounds={data.bounds}
            selectedId={selectedId}
            onSelect={setSelectedId}
          />
          <aside className="rounded-lg border border-border bg-surface-raised p-4">
            {selected ? (
              <dl className="space-y-3">
                {detailRow("Callsign", selected.callsign ?? "—")}
                {detailRow("Flight", selected.flightNumber ?? "—")}
                {detailRow("Airline", selected.airlineIcao ?? "—")}
                {detailRow("Registration / type", `${selected.registration ?? "—"} ${selected.aircraftType ?? ""}`.trim())}
                {detailRow("Route", `${selected.originIcao ?? "—"} → ${selected.destinationIcao ?? "—"}`)}
                {detailRow("Altitude", selected.altitudeFt != null ? `${selected.altitudeFt} ft` : "—")}
                {detailRow(
                  "Speed / vertical rate",
                  `${selected.groundSpeedKt != null ? `${selected.groundSpeedKt} kt` : "—"} / ${
                    selected.verticalSpeedFpm != null ? `${selected.verticalSpeedFpm} fpm` : "—"
                  }`
                )}
                {detailRow("Heading", selected.headingDegrees != null ? `${selected.headingDegrees}°` : "—")}
                {detailRow("Source", selected.source ?? "—")}
                {detailRow(
                  "Last updated",
                  selected.lastUpdatedAt ? formatDateTime(selected.lastUpdatedAt) : "—"
                )}
              </dl>
            ) : (
              <p className="text-sm text-ink-faint">Select an aircraft on the plot to see its details.</p>
            )}
          </aside>
        </div>
      )}
    </section>
  );
}
