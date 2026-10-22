import { useMemo, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { AlertTriangle, ArrowLeft } from "lucide-react";
import {
  completeTask,
  confirmTurnaroundPairing,
  createTurnaround,
  fetchFlight,
  fetchFlightAudit,
  fetchFlightRisk,
  fetchIncidents,
  fetchStandAssignmentsForFlight,
  fetchStands,
  fetchTurnaroundForFlight,
  fetchTurnaroundPairings,
  rejectTurnaroundPairing,
  unlinkTurnaroundPairing,
} from "../api";
import { canCompleteTasks, canMutateIncidentsAndStands, canViewAudit, rolesFromAccessToken, useAuth } from "../auth";
import { useTimeDisplay } from "../timeDisplay";
import { isStale } from "../format";
import { LifecycleBadge, RiskBadge, IncidentStatusBadge } from "../components/StatusBadges";
import { TurnaroundTimeline } from "../components/TurnaroundTimeline";
import { TurnaroundPairingSection } from "../components/TurnaroundPairingSection";
import { ErrorState, LoadingState, EmptyState } from "../components/QueryState";

type Tab = "summary" | "turnaround" | "stand" | "incidents" | "audit";

const NOT_PROVIDED = <span className="text-ink-faint">— not provided by source</span>;

export default function FlightDetail() {
  const { id } = useParams<{ id: string }>();
  const flightLegId = id!;
  const auth = useAuth();
  const roles = rolesFromAccessToken(auth.user?.access_token);
  const queryClient = useQueryClient();
  const { formatTime, formatDateTime } = useTimeDisplay();
  const [tab, setTab] = useState<Tab>("summary");

  const flightQuery = useQuery({ queryKey: ["flight", flightLegId], queryFn: () => fetchFlight(flightLegId) });
  const turnaroundQuery = useQuery({
    queryKey: ["turnaround", flightLegId],
    queryFn: () => fetchTurnaroundForFlight(flightLegId),
  });
  const incidentsQuery = useQuery({ queryKey: ["incidents"], queryFn: fetchIncidents });
  const riskQuery = useQuery({ queryKey: ["flight", flightLegId, "risk"], queryFn: () => fetchFlightRisk(flightLegId) });
  const standHistoryQuery = useQuery({
    queryKey: ["flight", flightLegId, "stand-assignments"],
    queryFn: () => fetchStandAssignmentsForFlight(flightLegId),
  });
  const standsQuery = useQuery({ queryKey: ["stands"], queryFn: fetchStands });
  const standCode = (standId: string) => standsQuery.data?.find((s) => s.id === standId)?.code ?? standId.slice(0, 8);
  const canSeeAudit = canViewAudit(roles);
  const auditQuery = useQuery({
    queryKey: ["flight", flightLegId, "audit"],
    queryFn: () => fetchFlightAudit(flightLegId),
    enabled: tab === "audit" && canSeeAudit,
  });

  const createTurnaroundMutation = useMutation({
    mutationFn: () => createTurnaround(flightLegId),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["turnaround", flightLegId] }),
  });

  // Turnaround pairings aren't scoped per-flight on the API (GET /v1/turnaround-pairings
  // takes an optional airport filter, not a flight filter), so we fetch the full list and
  // find the one row — if any — referencing this flight as either side.
  const pairingsQuery = useQuery({ queryKey: ["turnaround-pairings"], queryFn: () => fetchTurnaroundPairings() });
  const pairing = useMemo(
    () =>
      (pairingsQuery.data ?? []).find(
        (p) => p.inboundFlightId === flightLegId || p.outboundFlightId === flightLegId
      ),
    [pairingsQuery.data, flightLegId]
  );
  const [pairingActionError, setPairingActionError] = useState<string | null>(null);
  const confirmPairingMutation = useMutation({
    mutationFn: (id: string) => confirmTurnaroundPairing(id),
    onMutate: () => setPairingActionError(null),
    onError: (err) => setPairingActionError((err as Error).message),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["turnaround-pairings"] });
      queryClient.invalidateQueries({ queryKey: ["turnaround", flightLegId] });
    },
  });
  const rejectPairingMutation = useMutation({
    mutationFn: (id: string) => rejectTurnaroundPairing(id),
    onMutate: () => setPairingActionError(null),
    onError: (err) => setPairingActionError((err as Error).message),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["turnaround-pairings"] }),
  });
  const unlinkPairingMutation = useMutation({
    mutationFn: (id: string) => unlinkTurnaroundPairing(id),
    onMutate: () => setPairingActionError(null),
    onError: (err) => setPairingActionError((err as Error).message),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["turnaround-pairings"] }),
  });

  const [completingTaskId, setCompletingTaskId] = useState<string | null>(null);
  const [taskError, setTaskError] = useState<string | null>(null);
  const completeTaskMutation = useMutation({
    mutationFn: (taskId: string) => completeTask(turnaroundQuery.data!.id, taskId, { actualAt: new Date().toISOString() }),
    onMutate: (taskId) => {
      setCompletingTaskId(taskId);
      setTaskError(null);
    },
    onError: (err) => setTaskError((err as Error).message),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["turnaround", flightLegId] }),
    onSettled: () => setCompletingTaskId(null),
  });

  const pairedFlightId = pairing
    ? pairing.inboundFlightId === flightLegId
      ? pairing.outboundFlightId
      : pairing.inboundFlightId
    : null;
  const pairedFlightQuery = useQuery({
    queryKey: ["flight", pairedFlightId],
    queryFn: () => fetchFlight(pairedFlightId!),
    enabled: !!pairedFlightId,
  });
  const pairingRole = pairing?.inboundFlightId === flightLegId ? "inbound" : "outbound";

  const relatedIncidents = useMemo(
    () => (incidentsQuery.data ?? []).filter((i) => i.flightLegId === flightLegId),
    [incidentsQuery.data, flightLegId]
  );
  const currentStandAssignment = useMemo(
    () => (standHistoryQuery.data ?? []).find((a) => a.status === "ACTIVE"),
    [standHistoryQuery.data]
  );

  if (flightQuery.isLoading) return <LoadingState label="Loading flight…" />;
  if (flightQuery.error) return <ErrorState message={`Could not load flight: ${(flightQuery.error as Error).message}`} />;
  const flight = flightQuery.data!;
  const canMutate = canMutateIncidentsAndStands(roles);

  const tabs: { key: Tab; label: string; visible: boolean }[] = [
    { key: "summary", label: "Summary", visible: true },
    { key: "turnaround", label: "Turnaround", visible: true },
    { key: "stand", label: "Stand", visible: true },
    { key: "incidents", label: "Incidents", visible: true },
    { key: "audit", label: "Audit", visible: canSeeAudit },
  ];

  return (
    <section>
      <Link to="/flights" className="mb-3 inline-flex items-center gap-1 text-sm text-accent hover:underline">
        <ArrowLeft size={14} /> Back to flights
      </Link>

      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-xl font-semibold text-ink">
            {flight.carrier}
            {flight.flightNumber} — {flight.origin} → {flight.destination}
          </h1>
          <div className="mt-1 flex items-center gap-2">
            <LifecycleBadge lifecycle={flight.lifecycle} />
            {riskQuery.data && <RiskBadge level={riskQuery.data.level} lowConfidence={riskQuery.data.lowConfidence} />}
            {flight.cancelled && (
              <span className="inline-flex items-center gap-1 rounded-full border border-critical/40 bg-critical-soft px-2 py-0.5 text-xs font-medium text-critical">
                <AlertTriangle size={12} /> Cancelled
              </span>
            )}
            {flight.diverted && (
              <span className="inline-flex items-center gap-1 rounded-full border border-critical/40 bg-critical-soft px-2 py-0.5 text-xs font-medium text-critical">
                <AlertTriangle size={12} /> Diverted
              </span>
            )}
          </div>
        </div>
      </div>

      {isStale(flight.updatedAt) && (
        <div role="alert" className="mb-4 flex items-center gap-2 rounded-lg border border-warning/40 bg-warning-soft px-4 py-2 text-sm text-warning">
          Data may be stale — last updated {formatDateTime(flight.updatedAt)} from {flight.sourceSystem}.
        </div>
      )}

      <div className="mb-4 flex gap-1 border-b border-border">
        {tabs
          .filter((t) => t.visible)
          .map((t) => (
            <button
              key={t.key}
              onClick={() => setTab(t.key)}
              className={`-mb-px border-b-2 px-3 py-2 text-sm font-medium ${
                tab === t.key ? "border-accent text-accent" : "border-transparent text-ink-muted hover:text-ink"
              }`}
            >
              {t.label}
            </button>
          ))}
      </div>

      {tab === "summary" && (
        <div className="space-y-4">
          {riskQuery.data && (
            <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
              <h2 className="mb-2 text-sm font-semibold text-ink">Delay risk</h2>
              {riskQuery.data.reasons.length === 0 ? (
                <p className="text-sm text-ink-faint">No contributing factors.</p>
              ) : (
                <ul className="space-y-1 text-sm text-ink-muted">
                  {riskQuery.data.reasons.map((reason, index) => (
                    <li key={index}>{reason.explanation}</li>
                  ))}
                </ul>
              )}
            </div>
          )}

          <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
            <h2 className="mb-2 text-sm font-semibold text-ink">Aircraft & airline</h2>
            <dl className="grid grid-cols-2 gap-y-2 text-sm sm:grid-cols-4">
              <div>
                <dt className="text-xs uppercase tracking-wide text-ink-faint">Airline</dt>
                <dd className="text-ink">
                  {flight.airlineName ?? NOT_PROVIDED}
                  {(flight.airlineIata || flight.airlineIcao) && (
                    <span className="text-ink-faint"> ({[flight.airlineIata, flight.airlineIcao].filter(Boolean).join(" / ")})</span>
                  )}
                </dd>
              </div>
              <div>
                <dt className="text-xs uppercase tracking-wide text-ink-faint">Callsign</dt>
                <dd className="text-ink">{flight.callsign ?? NOT_PROVIDED}</dd>
              </div>
              <div>
                <dt className="text-xs uppercase tracking-wide text-ink-faint">Registration</dt>
                <dd className="text-ink">{flight.aircraftRegistration ?? NOT_PROVIDED}</dd>
              </div>
              <div>
                <dt className="text-xs uppercase tracking-wide text-ink-faint">Aircraft type</dt>
                <dd className="text-ink">{flight.aircraftType ?? NOT_PROVIDED}</dd>
              </div>
            </dl>
            {flight.codeshares.length > 0 && (
              <p className="mt-3 text-sm text-ink-muted">
                <span className="text-xs uppercase tracking-wide text-ink-faint">Codeshares: </span>
                {flight.codeshares.join(", ")}
              </p>
            )}
          </div>

          <table className="w-full overflow-hidden rounded-xl border border-border bg-surface-raised text-sm shadow-card dark:shadow-card-dark">
            <tbody>
              {(
                [
                  { label: "Service date", value: flight.serviceDate },
                  { label: "Source", value: flight.sourceSystem },
                  {
                    label: "Origin terminal/gate",
                    value:
                      flight.originTerminal || flight.originGate
                        ? `${flight.originTerminal ?? "—"} / ${flight.originGate ?? "—"}`
                        : NOT_PROVIDED,
                  },
                  {
                    label: "Destination terminal/gate",
                    value:
                      flight.destinationTerminal || flight.destinationGate
                        ? `${flight.destinationTerminal ?? "—"} / ${flight.destinationGate ?? "—"}`
                        : NOT_PROVIDED,
                  },
                  {
                    label: "Scheduled / Estimated / Actual OUT (off-block)",
                    value: `${formatTime(flight.scheduledOffBlock)} / ${formatTime(flight.estimatedOffBlock)} / ${formatTime(flight.actualOffBlock)}`,
                  },
                  {
                    label: "Scheduled / Estimated / Actual OFF (takeoff)",
                    value:
                      flight.scheduledTakeoff || flight.estimatedTakeoff || flight.actualTakeoff
                        ? `${formatTime(flight.scheduledTakeoff)} / ${formatTime(flight.estimatedTakeoff)} / ${formatTime(flight.actualTakeoff)}`
                        : NOT_PROVIDED,
                  },
                  {
                    label: "Scheduled / Estimated / Actual ON (landing)",
                    value:
                      flight.scheduledLanding || flight.estimatedLanding || flight.actualLanding
                        ? `${formatTime(flight.scheduledLanding)} / ${formatTime(flight.estimatedLanding)} / ${formatTime(flight.actualLanding)}`
                        : NOT_PROVIDED,
                  },
                  {
                    label: "Scheduled / Estimated / Actual IN (on-block)",
                    value: `${formatTime(flight.scheduledOnBlock)} / ${formatTime(flight.estimatedOnBlock)} / ${formatTime(flight.actualOnBlock)}`,
                  },
                  { label: "Updated", value: formatDateTime(flight.updatedAt) },
                ] as const
              ).map(({ label, value }) => (
                <tr key={label} className="border-b border-border last:border-0">
                  <th className="w-64 px-4 py-2 text-left font-medium text-ink-muted">{label}</th>
                  <td className="px-4 py-2 text-ink">{value}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {tab === "turnaround" && (
        <div className="space-y-4">
          <TurnaroundPairingSection
            pairing={pairing}
            pairingRole={pairingRole}
            pairedFlight={pairedFlightQuery.data}
            pairedFlightLoading={pairedFlightQuery.isLoading}
            canMutate={canMutate}
            actionError={pairingActionError}
            onConfirm={() => confirmPairingMutation.mutate(pairing!.id)}
            onReject={() => rejectPairingMutation.mutate(pairing!.id)}
            onUnlink={() => unlinkPairingMutation.mutate(pairing!.id)}
            confirmPending={confirmPairingMutation.isPending}
            rejectPending={rejectPairingMutation.isPending}
            unlinkPending={unlinkPairingMutation.isPending}
          />
          {turnaroundQuery.isLoading && <LoadingState label="Loading turnaround…" />}
          {!turnaroundQuery.isLoading && !turnaroundQuery.data && (
            <EmptyState message="No turnaround started yet.">
              {canMutate && (
                <button
                  disabled={createTurnaroundMutation.isPending}
                  onClick={() => createTurnaroundMutation.mutate()}
                  className="mt-2 rounded-lg bg-accent px-3 py-1.5 text-sm font-medium text-white hover:bg-accent-strong disabled:opacity-50"
                >
                  Start turnaround
                </button>
              )}
            </EmptyState>
          )}
          {turnaroundQuery.data && (
            <>
              {taskError && <div className="mb-3"><ErrorState message={`Could not complete task: ${taskError}`} /></div>}
              <TurnaroundTimeline
                tasks={turnaroundQuery.data.tasks}
                canComplete={canCompleteTasks(roles)}
                onComplete={(taskId) => completeTaskMutation.mutate(taskId)}
                completingTaskId={completingTaskId}
              />
            </>
          )}
        </div>
      )}

      {tab === "stand" && (
        <div className="space-y-4">
          <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
            <h2 className="mb-2 text-sm font-semibold text-ink">Current assignment</h2>
            {currentStandAssignment ? (
              <p className="text-sm text-ink-muted">
                Stand {standCode(currentStandAssignment.standId)} ({formatTime(currentStandAssignment.windowStart)} –{" "}
                {formatTime(currentStandAssignment.windowEnd)}), status {currentStandAssignment.status}
                {currentStandAssignment.override && " (override)"}
              </p>
            ) : (
              <p className="text-sm text-ink-faint">No stand assigned yet.</p>
            )}
          </div>

          <div>
            <h2 className="mb-2 text-sm font-semibold text-ink">Assignment history</h2>
            {standHistoryQuery.isLoading && <LoadingState label="Loading history…" />}
            {standHistoryQuery.data && standHistoryQuery.data.length === 0 && (
              <EmptyState message="No stand assignments recorded for this flight." />
            )}
            {standHistoryQuery.data && standHistoryQuery.data.length > 0 && (
              <div className="overflow-x-auto rounded-xl border border-border bg-surface-raised shadow-card dark:shadow-card-dark scroll-thin">
                <table className="w-full text-sm">
                  <thead className="border-b border-border bg-surface-sunken">
                    <tr>
                      <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-faint">Stand</th>
                      <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-faint">Window</th>
                      <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-faint">Status</th>
                      <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-faint">Override</th>
                    </tr>
                  </thead>
                  <tbody>
                    {standHistoryQuery.data.map((a) => (
                      <tr key={a.id} className="border-b border-border last:border-0">
                        <td className="px-3 py-2 text-ink">{standCode(a.standId)}</td>
                        <td className="whitespace-nowrap px-3 py-2 text-ink-muted">
                          {formatTime(a.windowStart)} – {formatTime(a.windowEnd)}
                        </td>
                        <td className="px-3 py-2 text-ink-muted">{a.status}</td>
                        <td className="px-3 py-2 text-ink-muted">{a.override ? "Yes" : "No"}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        </div>
      )}

      {tab === "incidents" && (
        <div>
          {relatedIncidents.length === 0 ? (
            <EmptyState message="No incidents for this flight." />
          ) : (
            <ul className="space-y-2">
              {relatedIncidents.map((incident) => (
                <li
                  key={incident.id}
                  className="flex items-center justify-between rounded-lg border border-border bg-surface-raised p-3 text-sm shadow-card dark:shadow-card-dark"
                >
                  <div>
                    <span className="font-medium text-ink">{incident.category}</span>
                    <span className="ml-2 text-ink-muted">{incident.description}</span>
                  </div>
                  <IncidentStatusBadge status={incident.status} />
                </li>
              ))}
            </ul>
          )}
        </div>
      )}

      {tab === "audit" && canSeeAudit && (
        <div>
          {auditQuery.isLoading && <LoadingState label="Loading audit history…" />}
          {auditQuery.error && <ErrorState message={`Could not load audit history: ${(auditQuery.error as Error).message}`} />}
          {auditQuery.data && auditQuery.data.length === 0 && (
            <EmptyState message="No audit events recorded for this flight yet." />
          )}
          {auditQuery.data && auditQuery.data.length > 0 && (
            <ul className="space-y-2">
              {auditQuery.data.map((event) => (
                <li key={event.id} className="rounded-lg border border-border bg-surface-raised p-3 text-sm shadow-card dark:shadow-card-dark">
                  <div className="flex items-center justify-between">
                    <span className="font-medium text-ink">{event.action}</span>
                    <span className="text-xs text-ink-faint">{formatDateTime(event.occurredAt)}</span>
                  </div>
                  <p className="mt-1 text-xs text-ink-muted">
                    {event.actor} · {event.target}
                    {event.beforeRef || event.afterRef ? ` · ${event.beforeRef ?? "—"} → ${event.afterRef ?? "—"}` : ""}
                  </p>
                </li>
              ))}
            </ul>
          )}
        </div>
      )}
    </section>
  );
}
