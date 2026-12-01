import { useState } from "react";
import { useParams, Link } from "react-router-dom";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { AlertTriangle, ArrowLeft, PlayCircle } from "lucide-react";
import {
  acceptAllocation,
  acknowledgeVisitDrift,
  approveAllocation,
  AllocationConflictError,
  cancelAllocation,
  completeAllocation,
  fetchFlight,
  fetchResourcePools,
  fetchResources,
  fetchStands,
  fetchVisitResources,
  fetchWorkAreaInstances,
  generateRequirements,
  noShowAllocation,
  pauseAllocation,
  proposeAllocation,
  recordActualSegment,
  resumeAllocation,
  startAllocation,
} from "../api";
import { canManageAllocations, canOperateAllocations, rolesFromAccessToken, useAuth } from "../auth";
import { useTimeDisplay } from "../timeDisplay";
import { LoadingState, ErrorState, EmptyState } from "../components/QueryState";
import { Badge, type BadgeTone } from "../components/Badge";
import type { AllocationStatus, AllocationView } from "../types";

const STATUS_TONE: Record<AllocationStatus, BadgeTone> = {
  DRAFT: "neutral",
  PROPOSED: "accent",
  APPROVED: "accent",
  ACCEPTED: "accent",
  IN_PROGRESS: "success",
  PAUSED: "warning",
  COMPLETED: "success",
  CANCELLED: "neutral",
  NO_SHOW: "critical",
};

/**
 * Full-page visit detail (not a drawer, unlike FlightDetailDrawer — the requirement/
 * allocation/metrics content here is too deep for a slide-over, same reasoning
 * FlightDetail.tsx's own full page already established for rich content). Calling
 * fetchVisitResources is what actually creates the AircraftVisit row server-side
 * (get-or-create) — this page, not AircraftResourceBoard, owns that.
 */
export default function VisitResourceDetail() {
  const { flightLegId } = useParams<{ flightLegId: string }>();
  const auth = useAuth();
  const roles = rolesFromAccessToken(auth.user?.access_token);
  const queryClient = useQueryClient();
  const { formatDateTime } = useTimeDisplay();

  const visitQuery = useQuery({
    queryKey: ["visit-resources", flightLegId],
    queryFn: () => fetchVisitResources(flightLegId!),
    enabled: !!flightLegId,
    refetchInterval: 20_000,
  });
  const flightQuery = useQuery({
    queryKey: ["flight", flightLegId],
    queryFn: () => fetchFlight(flightLegId!),
    enabled: !!flightLegId,
  });
  const standsQuery = useQuery({ queryKey: ["stands"], queryFn: fetchStands });
  const resourcesQuery = useQuery({ queryKey: ["resources"], queryFn: fetchResources });
  const poolsQuery = useQuery({ queryKey: ["resource-pools"], queryFn: () => fetchResourcePools() });
  const instancesQuery = useQuery({ queryKey: ["workareas", "instances"], queryFn: fetchWorkAreaInstances });

  const invalidateVisit = () => queryClient.invalidateQueries({ queryKey: ["visit-resources", flightLegId] });

  const [serviceType, setServiceType] = useState("ARRIVAL");
  const generateMutation = useMutation({
    mutationFn: () => generateRequirements(flightLegId!, "GENERIC", serviceType),
    onSuccess: invalidateVisit,
  });
  const acknowledgeMutation = useMutation({
    mutationFn: () => acknowledgeVisitDrift(flightLegId!),
    onSuccess: invalidateVisit,
  });

  const [proposeForm, setProposeForm] = useState({
    requirementId: "",
    workAreaInstanceId: "",
    mode: "NAMED" as "NAMED" | "POOL",
    resourceId: "",
    poolId: "",
    poolQuantity: 1,
    windowStart: "",
    windowEnd: "",
    serviceLocation: "AT_STAND" as const,
  });
  const [proposeError, setProposeError] = useState<string | null>(null);
  const proposeMutation = useMutation({
    mutationFn: () =>
      proposeAllocation(flightLegId!, {
        requirementId: proposeForm.requirementId || null,
        workAreaInstanceId: proposeForm.workAreaInstanceId,
        mode: proposeForm.mode,
        resourceId: proposeForm.mode === "NAMED" ? proposeForm.resourceId : null,
        poolId: proposeForm.mode === "POOL" ? proposeForm.poolId : null,
        poolQuantity: proposeForm.mode === "POOL" ? Number(proposeForm.poolQuantity) : null,
        windowStart: new Date(proposeForm.windowStart).toISOString(),
        windowEnd: new Date(proposeForm.windowEnd).toISOString(),
        serviceLocation: proposeForm.serviceLocation,
      }),
    onMutate: () => setProposeError(null),
    onError: (err) => setProposeError(err instanceof AllocationConflictError ? err.message : (err as Error).message),
    onSuccess: invalidateVisit,
  });

  const transitionMutation = useMutation({
    mutationFn: ({ id, action }: { id: string; action: string }) => {
      const fn = { approve: approveAllocation, accept: acceptAllocation, start: startAllocation,
        pause: pauseAllocation, resume: resumeAllocation, complete: completeAllocation,
        "no-show": noShowAllocation }[action];
      if (action === "cancel") return cancelAllocation(id, "Cancelled from Aircraft Resource Board");
      return fn ? fn(id) : Promise.reject(new Error("Unknown action"));
    },
    onSuccess: invalidateVisit,
  });

  const recordActualMutation = useMutation({
    mutationFn: (allocationId: string) =>
      recordActualSegment(allocationId, {
        actualStart: new Date().toISOString(),
        confirmationSource: "manual-ui",
        serviceLocation: "AT_STAND",
      }),
    onSuccess: invalidateVisit,
  });

  if (!flightLegId) return <ErrorState message="No flight specified." />;
  if (visitQuery.isLoading || flightQuery.isLoading) return <LoadingState label="Loading visit resources…" />;
  if (visitQuery.error) return <ErrorState message={`Could not load visit resources: ${(visitQuery.error as Error).message}`} />;
  if (flightQuery.error) return <ErrorState message={`Could not load flight: ${(flightQuery.error as Error).message}`} />;

  const visit = visitQuery.data!;
  const flight = flightQuery.data!;
  const standsById = new Map((standsQuery.data ?? []).map((s) => [s.id, s]));
  const resourcesById = new Map((resourcesQuery.data ?? []).map((r) => [r.id, r]));
  const instancesById = new Map((instancesQuery.data ?? []).map((i) => [i.id, i]));
  const canManage = canManageAllocations(roles);
  const canOperate = canOperateAllocations(roles);

  const nextActions: Record<AllocationStatus, { action: string; label: string; allowed: boolean }[]> = {
    DRAFT: [],
    PROPOSED: [{ action: "approve", label: "Approve", allowed: canManage }],
    APPROVED: [
      { action: "accept", label: "Accept", allowed: canOperate },
      { action: "no-show", label: "No-show", allowed: canOperate },
      { action: "cancel", label: "Cancel", allowed: canManage },
    ],
    ACCEPTED: [
      { action: "start", label: "Start", allowed: canOperate },
      { action: "no-show", label: "No-show", allowed: canOperate },
      { action: "cancel", label: "Cancel", allowed: canManage },
    ],
    IN_PROGRESS: [
      { action: "pause", label: "Pause", allowed: canOperate },
      { action: "complete", label: "Complete", allowed: canOperate },
    ],
    PAUSED: [
      { action: "resume", label: "Resume", allowed: canOperate },
      { action: "complete", label: "Complete", allowed: canOperate },
    ],
    COMPLETED: [],
    CANCELLED: [],
    NO_SHOW: [],
  };

  return (
    <section className="max-w-5xl space-y-4">
      <Link to="/resources" className="inline-flex items-center gap-1 text-sm text-ink-faint hover:text-ink">
        <ArrowLeft size={14} /> Back to Aircraft Resource Board
      </Link>

      <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h1 className="text-xl font-semibold text-ink">
            {flight.carrier}{flight.flightNumber} — {flight.origin} → {flight.destination}
          </h1>
          <Badge tone={visit.lifecycle === "OPEN" ? "success" : "neutral"}>{visit.lifecycle}</Badge>
        </div>
        <p className="mt-1 text-sm text-ink-muted">
          Registration: {visit.aircraftRegistration ?? "not provided by source"} · Visit id: {visit.visitId}
        </p>

        {visit.needsImpactReview && (
          <div className="mt-3 flex items-start justify-between gap-3 rounded-lg border border-warning/40 bg-warning-soft px-3 py-2 text-sm text-warning">
            <div className="flex items-start gap-2">
              <AlertTriangle size={16} className="mt-0.5 shrink-0" />
              Flight times, registration or terminal have changed since requirements/allocations were last reviewed.
              Existing allocations were not moved automatically.
            </div>
            <button
              onClick={() => acknowledgeMutation.mutate()}
              disabled={acknowledgeMutation.isPending}
              className="shrink-0 rounded-lg border border-warning/40 px-2 py-1 text-xs font-medium hover:bg-warning/10"
            >
              Acknowledge
            </button>
          </div>
        )}
      </div>

      <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
        <h2 className="mb-2 text-sm font-semibold text-ink">Stand history</h2>
        {visit.standHistory.length === 0 ? (
          <EmptyState message="No stand assignments recorded for this visit yet." />
        ) : (
          <ul className="space-y-1 text-sm">
            {visit.standHistory.map((s) => (
              <li key={s.id} className="flex justify-between border-b border-border/50 py-1 text-ink">
                <span>{standsById.get(s.standId)?.code ?? s.standId}</span>
                <span className="text-ink-faint">
                  {formatDateTime(s.windowStart)} – {formatDateTime(s.windowEnd)} ({s.status})
                </span>
              </li>
            ))}
          </ul>
        )}
      </div>

      <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
        <div className="mb-2 flex items-center justify-between">
          <h2 className="text-sm font-semibold text-ink">Required vs. assigned vs. actual by work area</h2>
          {canManage && (
            <div className="flex items-center gap-2 text-xs">
              <select
                className="rounded-lg border border-border bg-surface px-2 py-1"
                value={serviceType}
                onChange={(e) => setServiceType(e.target.value)}
              >
                <option value="ARRIVAL">Arrival</option>
                <option value="DEPARTURE">Departure</option>
                <option value="TURNAROUND">Turnaround</option>
              </select>
              <button
                onClick={() => generateMutation.mutate()}
                disabled={generateMutation.isPending}
                className="rounded-lg bg-accent px-2 py-1 font-medium text-white hover:bg-accent-strong disabled:opacity-50"
              >
                Generate requirements
              </button>
            </div>
          )}
        </div>
        {generateMutation.data && generateMutation.data.skippedTemplates.length > 0 && (
          <p className="mb-2 text-xs text-warning">
            Skipped (no configured work area): {generateMutation.data.skippedTemplates.join("; ")}
          </p>
        )}
        {visit.metricsByWorkArea.length === 0 ? (
          <EmptyState message="No requirements generated yet for this visit." />
        ) : (
          <table className="w-full text-sm">
            <thead>
              <tr className="border-b border-border text-left text-ink-faint">
                <th className="py-1 pr-2 font-medium">Work area / role</th>
                <th className="py-1 pr-2 font-medium">Required</th>
                <th className="py-1 pr-2 font-medium">Assigned</th>
                <th className="py-1 pr-2 font-medium">Actual</th>
                <th className="py-1 pr-2 font-medium">Coverage</th>
                <th className="py-1 pr-2 font-medium">Shortfall</th>
              </tr>
            </thead>
            <tbody>
              {visit.metricsByWorkArea.map((m) => (
                <tr key={`${m.workAreaInstanceId}-${m.roleOrType}`} className="border-b border-border/50">
                  <td className="py-1 pr-2 text-ink">
                    {instancesById.get(m.workAreaInstanceId)?.displayLabel ?? m.workAreaInstanceId} / {m.roleOrType}
                  </td>
                  <td className="py-1 pr-2 text-ink">{m.required}</td>
                  <td className="py-1 pr-2 text-ink">{m.assigned}</td>
                  <td className="py-1 pr-2 text-ink">{m.actual}</td>
                  <td className="py-1 pr-2 text-ink">{m.coveragePercent === null ? "N/A" : `${m.coveragePercent.toFixed(0)}%`}</td>
                  <td className={`py-1 pr-2 ${m.shortfall > 0 ? "text-critical" : "text-ink"}`}>{m.shortfall}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}

        <div className="mt-3 grid grid-cols-2 gap-3 border-t border-border pt-3 text-sm sm:grid-cols-4">
          <div>
            <p className="text-ink-faint">Distinct people</p>
            <p className="font-medium text-ink">{visit.aggregate.distinctPeopleCount}</p>
          </div>
          <div>
            <p className="text-ink-faint">Staff-hours{visit.aggregate.provisional ? " (provisional)" : ""}</p>
            <p className="font-medium text-ink">{visit.aggregate.staffHours.toFixed(1)}</p>
          </div>
          <div>
            <p className="text-ink-faint">Actual staffing completeness</p>
            <p className="font-medium text-ink">
              {visit.aggregate.actualStaffingCompletenessPercent === null
                ? "N/A"
                : `${visit.aggregate.actualStaffingCompletenessPercent.toFixed(0)}%`}
            </p>
          </div>
          <div>
            <p className="text-ink-faint">Named equipment</p>
            <p className="font-medium text-ink">
              {Object.entries(visit.aggregate.namedEquipmentUnitsByType).map(([type, n]) => `${type}: ${n}`).join(", ") || "—"}
            </p>
          </div>
        </div>
      </div>

      {canManage && (
        <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
          <h2 className="mb-3 text-sm font-semibold text-ink">Propose allocation</h2>
          <form
            className="grid grid-cols-2 gap-2 sm:grid-cols-4"
            onSubmit={(e) => {
              e.preventDefault();
              proposeMutation.mutate();
            }}
          >
            <select
              className="rounded-lg border border-border bg-surface px-2 py-1.5 text-sm"
              value={proposeForm.requirementId}
              onChange={(e) => setProposeForm({ ...proposeForm, requirementId: e.target.value })}
            >
              <option value="">No requirement (ad-hoc)</option>
              {visit.requirements.map((r) => (
                <option key={r.id} value={r.id}>
                  {instancesById.get(r.workAreaInstanceId)?.displayLabel ?? r.workAreaInstanceId} / {r.roleOrType} (×{r.quantity})
                </option>
              ))}
            </select>
            <select
              className="rounded-lg border border-border bg-surface px-2 py-1.5 text-sm"
              value={proposeForm.workAreaInstanceId}
              onChange={(e) => setProposeForm({ ...proposeForm, workAreaInstanceId: e.target.value })}
              required
            >
              <option value="">Work area…</option>
              {(instancesQuery.data ?? []).filter((i) => i.active).map((i) => (
                <option key={i.id} value={i.id}>{i.displayLabel} ({i.scope === "TERMINAL" ? i.terminal : i.scope})</option>
              ))}
            </select>
            <select
              className="rounded-lg border border-border bg-surface px-2 py-1.5 text-sm"
              value={proposeForm.mode}
              onChange={(e) => setProposeForm({ ...proposeForm, mode: e.target.value as "NAMED" | "POOL" })}
            >
              <option value="NAMED">Named</option>
              <option value="POOL">Pool</option>
            </select>
            {proposeForm.mode === "NAMED" ? (
              <select
                className="rounded-lg border border-border bg-surface px-2 py-1.5 text-sm"
                value={proposeForm.resourceId}
                onChange={(e) => setProposeForm({ ...proposeForm, resourceId: e.target.value })}
                required
              >
                <option value="">Resource…</option>
                {(resourcesQuery.data ?? []).filter((r) => r.active).map((r) => (
                  <option key={r.id} value={r.id}>{r.displayName} ({r.roleOrType})</option>
                ))}
              </select>
            ) : (
              <div className="flex gap-1">
                <select
                  className="w-2/3 rounded-lg border border-border bg-surface px-2 py-1.5 text-sm"
                  value={proposeForm.poolId}
                  onChange={(e) => setProposeForm({ ...proposeForm, poolId: e.target.value })}
                  required
                >
                  <option value="">Pool…</option>
                  {(poolsQuery.data ?? []).map((p) => (
                    <option key={p.id} value={p.id}>{p.roleOrType} (cap. {p.capacity})</option>
                  ))}
                </select>
                <input
                  type="number"
                  min={1}
                  className="w-1/3 rounded-lg border border-border bg-surface px-2 py-1.5 text-sm"
                  value={proposeForm.poolQuantity}
                  onChange={(e) => setProposeForm({ ...proposeForm, poolQuantity: Number(e.target.value) })}
                />
              </div>
            )}
            <input
              type="datetime-local"
              className="rounded-lg border border-border bg-surface px-2 py-1.5 text-sm"
              value={proposeForm.windowStart}
              onChange={(e) => setProposeForm({ ...proposeForm, windowStart: e.target.value })}
              required
            />
            <input
              type="datetime-local"
              className="rounded-lg border border-border bg-surface px-2 py-1.5 text-sm"
              value={proposeForm.windowEnd}
              onChange={(e) => setProposeForm({ ...proposeForm, windowEnd: e.target.value })}
              required
            />
            <button
              type="submit"
              disabled={proposeMutation.isPending}
              className="rounded-lg bg-accent px-3 py-1.5 text-sm font-medium text-white hover:bg-accent-strong disabled:opacity-50"
            >
              Propose
            </button>
          </form>
          {proposeError && <p className="mt-2 text-sm text-critical">{proposeError}</p>}
        </div>
      )}

      <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
        <h2 className="mb-2 text-sm font-semibold text-ink">Allocations</h2>
        {visit.allocations.length === 0 ? (
          <EmptyState message="No allocations proposed yet." />
        ) : (
          <ul className="space-y-2">
            {visit.allocations.map((a: AllocationView) => (
              <li key={a.id} className="flex flex-wrap items-center justify-between gap-2 border-b border-border/50 py-2 text-sm">
                <div>
                  <span className="font-medium text-ink">
                    {a.mode === "NAMED" ? (a.resourceName ?? resourcesById.get(a.resourceId ?? "")?.displayName ?? "Named resource") : `Pool ×${a.poolQuantity}`}
                  </span>
                  <span className="ml-2 text-ink-faint">
                    {instancesById.get(a.workAreaInstanceId)?.displayLabel ?? a.workAreaInstanceId}
                    {a.roleOrType ? ` / ${a.roleOrType}` : ""} · {formatDateTime(a.windowStart)}–{formatDateTime(a.windowEnd)}
                  </span>
                </div>
                <div className="flex items-center gap-2">
                  <Badge tone={STATUS_TONE[a.status]}>{a.status}</Badge>
                  {nextActions[a.status].filter((na) => na.allowed).map((na) => (
                    <button
                      key={na.action}
                      onClick={() => transitionMutation.mutate({ id: a.id, action: na.action })}
                      disabled={transitionMutation.isPending}
                      className="rounded-full border border-border px-2 py-0.5 text-xs hover:bg-surface-sunken disabled:opacity-50"
                    >
                      {na.label}
                    </button>
                  ))}
                  {canOperate && (a.status === "IN_PROGRESS" || a.status === "ACCEPTED") && (
                    <button
                      onClick={() => recordActualMutation.mutate(a.id)}
                      disabled={recordActualMutation.isPending}
                      title="Record actual deployment starting now"
                      className="rounded-full border border-border px-2 py-0.5 text-xs hover:bg-surface-sunken disabled:opacity-50"
                    >
                      <PlayCircle size={12} className="mr-1 inline" /> Record actual
                    </button>
                  )}
                </div>
              </li>
            ))}
          </ul>
        )}
      </div>
    </section>
  );
}
