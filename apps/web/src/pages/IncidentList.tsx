import { useMemo, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { assignIncident, createIncident, fetchIncidents, resolveIncident } from "../api";
import { canMutateIncidentsAndStands, rolesFromAccessToken, useAuth } from "../auth";
import { useTimeDisplay } from "../timeDisplay";
import { IncidentStatusBadge } from "../components/StatusBadges";
import { ErrorState, LoadingState, EmptyState } from "../components/QueryState";
import type { IncidentStatus } from "../types";

function ageLabel(openedAt: string): string {
  const minutes = Math.max(0, Math.round((Date.now() - new Date(openedAt).getTime()) / 60_000));
  if (minutes < 60) return `${minutes}m`;
  const hours = Math.floor(minutes / 60);
  return `${hours}h ${minutes % 60}m`;
}

export default function IncidentList() {
  const auth = useAuth();
  const roles = rolesFromAccessToken(auth.user?.access_token);
  const canMutate = canMutateIncidentsAndStands(roles);
  const queryClient = useQueryClient();
  const { formatDateTime } = useTimeDisplay();

  const { data: incidents, error, isLoading } = useQuery({ queryKey: ["incidents"], queryFn: fetchIncidents });

  const [category, setCategory] = useState("BAGGAGE_DELAY");
  const [description, setDescription] = useState("");
  const [owners, setOwners] = useState<Record<string, string>>({});
  const [statusFilter, setStatusFilter] = useState<IncidentStatus | "">("");
  const [categoryFilter, setCategoryFilter] = useState("");

  const invalidate = () => queryClient.invalidateQueries({ queryKey: ["incidents"] });

  const createMutation = useMutation({
    mutationFn: () => createIncident({ category, description, flightLegId: null, standId: null }),
    onSuccess: () => {
      setDescription("");
      invalidate();
    },
  });

  const assignMutation = useMutation({
    mutationFn: ({ id, owner }: { id: string; owner: string }) => assignIncident(id, { owner }),
    onSuccess: invalidate,
  });

  const resolveMutation = useMutation({
    mutationFn: (id: string) => resolveIncident(id),
    onSuccess: invalidate,
  });

  const categories = useMemo(
    () => Array.from(new Set((incidents ?? []).map((i) => i.category))).sort(),
    [incidents]
  );

  const visibleIncidents = useMemo(
    () =>
      (incidents ?? []).filter(
        (i) => (!statusFilter || i.status === statusFilter) && (!categoryFilter || i.category === categoryFilter)
      ),
    [incidents, statusFilter, categoryFilter]
  );

  if (isLoading) return <LoadingState label="Loading incidents…" />;
  if (error) return <ErrorState message={`Could not load incidents: ${(error as Error).message}`} />;

  return (
    <section>
      <h1 className="mb-4 text-xl font-semibold text-ink">Incidents & Exceptions</h1>

      <div className="mb-4 flex flex-wrap items-center gap-3">
        <label className="flex items-center gap-2 text-sm text-ink-muted">
          Status:
          <select
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value as IncidentStatus | "")}
            className="rounded-lg border border-border bg-surface-raised px-2 py-1"
          >
            <option value="">All</option>
            <option value="OPEN">Open</option>
            <option value="ASSIGNED">Assigned</option>
            <option value="RESOLVED">Resolved</option>
          </select>
        </label>
        <label className="flex items-center gap-2 text-sm text-ink-muted">
          Category:
          <select
            value={categoryFilter}
            onChange={(e) => setCategoryFilter(e.target.value)}
            className="rounded-lg border border-border bg-surface-raised px-2 py-1"
          >
            <option value="">All</option>
            {categories.map((c) => (
              <option key={c} value={c}>
                {c}
              </option>
            ))}
          </select>
        </label>
      </div>

      {canMutate && (
        <form
          onSubmit={(e) => {
            e.preventDefault();
            createMutation.mutate();
          }}
          className="mb-4 flex flex-wrap items-end gap-3 rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark"
        >
          <label className="flex flex-col gap-1 text-sm text-ink-muted">
            Category
            <select
              value={category}
              onChange={(e) => setCategory(e.target.value)}
              className="rounded-lg border border-border bg-surface px-2 py-1"
            >
              <option value="BAGGAGE_DELAY">Baggage delay</option>
              <option value="STAND_CONFLICT">Stand conflict</option>
              <option value="GROUND_EQUIPMENT">Ground equipment</option>
              <option value="OTHER">Other</option>
            </select>
          </label>
          <label className="flex flex-1 flex-col gap-1 text-sm text-ink-muted">
            Description
            <input
              required
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              placeholder="Short description"
              className="rounded-lg border border-border bg-surface px-2 py-1"
            />
          </label>
          <button
            type="submit"
            disabled={createMutation.isPending}
            className="rounded-lg bg-accent px-3 py-1.5 text-sm font-medium text-white hover:bg-accent-strong disabled:opacity-50"
          >
            Report incident
          </button>
        </form>
      )}

      {visibleIncidents.length === 0 ? (
        <EmptyState message="No incidents match the current filters." />
      ) : (
        <div className="overflow-x-auto rounded-xl border border-border bg-surface-raised shadow-card dark:shadow-card-dark scroll-thin">
          <table className="w-full text-sm">
            <thead className="border-b border-border bg-surface-sunken">
              <tr>
                <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-faint">Category</th>
                <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-faint">Description</th>
                <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-faint">Status</th>
                <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-faint">Owner</th>
                <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-faint">Age</th>
                <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-faint">Opened</th>
                {canMutate && <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-faint">Actions</th>}
              </tr>
            </thead>
            <tbody>
              {visibleIncidents.map((incident) => (
                <tr key={incident.id} className="border-b border-border last:border-0">
                  <td className="px-3 py-2 text-ink">{incident.category}</td>
                  <td className="px-3 py-2 text-ink-muted">{incident.description}</td>
                  <td className="px-3 py-2">
                    <IncidentStatusBadge status={incident.status} />
                  </td>
                  <td className="px-3 py-2 text-ink-muted">{incident.owner ?? "—"}</td>
                  <td className="whitespace-nowrap px-3 py-2 text-ink-muted">{ageLabel(incident.openedAt)}</td>
                  <td className="whitespace-nowrap px-3 py-2 text-ink-muted">{formatDateTime(incident.openedAt)}</td>
                  {canMutate && (
                    <td className="whitespace-nowrap px-3 py-2">
                      {incident.status !== "RESOLVED" && (
                        <div className="flex items-center gap-1">
                          <input
                            placeholder="owner"
                            value={owners[incident.id] ?? ""}
                            onChange={(e) => setOwners({ ...owners, [incident.id]: e.target.value })}
                            className="w-24 rounded-md border border-border bg-surface px-1.5 py-0.5 text-xs"
                          />
                          <button
                            disabled={!owners[incident.id] || assignMutation.isPending}
                            onClick={() => assignMutation.mutate({ id: incident.id, owner: owners[incident.id] })}
                            className="rounded-md bg-surface-sunken px-2 py-0.5 text-xs font-medium text-ink hover:bg-border disabled:opacity-50"
                          >
                            Assign
                          </button>
                          <button
                            disabled={resolveMutation.isPending}
                            onClick={() => resolveMutation.mutate(incident.id)}
                            className="rounded-md bg-success px-2 py-0.5 text-xs font-medium text-white hover:brightness-95 disabled:opacity-50"
                          >
                            Resolve
                          </button>
                        </div>
                      )}
                    </td>
                  )}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}
