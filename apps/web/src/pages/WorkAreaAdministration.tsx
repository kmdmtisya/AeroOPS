import { useState } from "react";
import { Navigate } from "react-router-dom";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { AlertTriangle, Upload } from "lucide-react";
import {
  applyWorkAreaImport,
  createWorkAreaInstance,
  fetchWorkAreaCatalogue,
  fetchWorkAreaInstances,
  previewWorkAreaImport,
  setWorkAreaInstanceActive,
} from "../api";
import { canAdmin, rolesFromAccessToken, useAuth } from "../auth";
import { LoadingState, ErrorState } from "../components/QueryState";
import { Badge } from "../components/Badge";
import type { WorkAreaImportResult } from "../types";

const DESCRIPTION_STATUS_TONE = {
  PROPOSED: "accent",
  UNVERIFIED: "warning",
  CONFIRMED: "success",
} as const;

/**
 * Work-area configuration matrix (spec §8): work areas as rows, the tenant's configured
 * terminal/shared instances as columns-of-one (each instance shown as a chip under its
 * master row), plus a CSV bulk-import flow with a mandatory preview step before apply. This
 * is a new UI pattern for this app — no existing admin matrix/grid-editable page to extend
 * (see docs/AEROOPS_EXECUTION_PLAN_PHASE10.md) — kept to the same card/typography language
 * every other page already uses.
 */
export default function WorkAreaAdministration() {
  const auth = useAuth();
  const roles = rolesFromAccessToken(auth.user?.access_token);
  const queryClient = useQueryClient();

  const catalogueQuery = useQuery({ queryKey: ["workareas", "catalogue"], queryFn: fetchWorkAreaCatalogue });
  const instancesQuery = useQuery({ queryKey: ["workareas", "instances"], queryFn: fetchWorkAreaInstances });

  const [newInstance, setNewInstance] = useState({ sourceCode: "", scope: "TERMINAL", terminal: "", organization: "" });
  const [csvText, setCsvText] = useState(
    "source_code,scope,terminal,organization,service_mode\nRAMP,TERMINAL,T1,Ground Handling Co.,AT_STAND",
  );
  const [importResult, setImportResult] = useState<WorkAreaImportResult | null>(null);

  const createMutation = useMutation({
    mutationFn: createWorkAreaInstance,
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["workareas", "instances"] });
      setNewInstance({ sourceCode: "", scope: "TERMINAL", terminal: "", organization: "" });
    },
  });

  const toggleActiveMutation = useMutation({
    mutationFn: ({ id, active }: { id: string; active: boolean }) => setWorkAreaInstanceActive(id, active),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["workareas", "instances"] }),
  });

  const previewMutation = useMutation({
    mutationFn: previewWorkAreaImport,
    onSuccess: setImportResult,
  });

  const applyMutation = useMutation({
    mutationFn: applyWorkAreaImport,
    onSuccess: (result) => {
      setImportResult(result);
      queryClient.invalidateQueries({ queryKey: ["workareas", "instances"] });
    },
  });

  if (!canAdmin(roles)) {
    return <Navigate to="/overview" replace />;
  }

  if (catalogueQuery.isLoading || instancesQuery.isLoading) return <LoadingState label="Loading work areas…" />;
  if (catalogueQuery.error) {
    return <ErrorState message={`Could not load work-area catalogue: ${(catalogueQuery.error as Error).message}`} />;
  }
  if (instancesQuery.error) {
    return <ErrorState message={`Could not load work-area instances: ${(instancesQuery.error as Error).message}`} />;
  }

  const catalogue = catalogueQuery.data ?? [];
  const instances = instancesQuery.data ?? [];

  return (
    <section className="max-w-4xl space-y-4">
      <h1 className="text-xl font-semibold text-ink">Work Area Configuration</h1>
      <p className="text-sm text-ink-muted">
        The 33 supplied work-area codes below are seeded once from{" "}
        <code className="font-mono">docs/AEROOPS_WORKAREA_RESOURCE_ALLOCATION.md</code>. Most display labels remain
        unverified business vocabulary — enabling a terminal/shared instance does not confirm what the code means,
        only where it operates.
      </p>

      <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
        <h2 className="mb-3 text-sm font-semibold text-ink">Master catalogue ({catalogue.length} codes)</h2>
        <div className="overflow-x-auto">
          <table className="w-full text-sm">
            <thead>
              <tr className="border-b border-border text-left text-ink-faint">
                <th className="py-1.5 pr-3 font-medium">Source code</th>
                <th className="py-1.5 pr-3 font-medium">Display label</th>
                <th className="py-1.5 pr-3 font-medium">Status</th>
                <th className="py-1.5 pr-3 font-medium">Instances configured</th>
              </tr>
            </thead>
            <tbody>
              {catalogue.map((master) => {
                const masterInstances = instances.filter((i) => i.masterId === master.id);
                return (
                  <tr key={master.id} className="border-b border-border/50">
                    <td className="py-1.5 pr-3 font-mono text-xs text-ink">{master.sourceCode}</td>
                    <td className="py-1.5 pr-3 text-ink">{master.displayLabel}</td>
                    <td className="py-1.5 pr-3">
                      <Badge tone={DESCRIPTION_STATUS_TONE[master.descriptionStatus]}>{master.descriptionStatus}</Badge>
                    </td>
                    <td className="py-1.5 pr-3">
                      {masterInstances.length === 0 ? (
                        <span className="text-ink-faint">—</span>
                      ) : (
                        <div className="flex flex-wrap gap-1">
                          {masterInstances.map((instance) => (
                            <button
                              key={instance.id}
                              onClick={() => toggleActiveMutation.mutate({ id: instance.id, active: !instance.active })}
                              title="Click to toggle enabled/disabled"
                              className={`rounded-full border px-2 py-0.5 text-xs ${
                                instance.active
                                  ? "border-success/40 bg-success-soft text-success"
                                  : "border-border bg-surface-sunken text-ink-faint line-through"
                              }`}
                            >
                              {instance.scope === "TERMINAL" ? instance.terminal : instance.scope}
                            </button>
                          ))}
                        </div>
                      )}
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      </div>

      <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
        <h2 className="mb-3 text-sm font-semibold text-ink">Enable a work area</h2>
        <form
          className="grid grid-cols-2 gap-3 sm:grid-cols-4"
          onSubmit={(e) => {
            e.preventDefault();
            createMutation.mutate({
              sourceCode: newInstance.sourceCode,
              scope: newInstance.scope as "TERMINAL" | "SHARED" | "OFF_AIRPORT",
              terminal: newInstance.scope === "TERMINAL" ? newInstance.terminal : null,
              organization: newInstance.organization || null,
            });
          }}
        >
          <select
            className="rounded-lg border border-border bg-surface px-2 py-1.5 text-sm"
            value={newInstance.sourceCode}
            onChange={(e) => setNewInstance({ ...newInstance, sourceCode: e.target.value })}
            required
          >
            <option value="">Work area…</option>
            {catalogue.map((m) => (
              <option key={m.id} value={m.sourceCode}>
                {m.sourceCode} — {m.displayLabel}
              </option>
            ))}
          </select>
          <select
            className="rounded-lg border border-border bg-surface px-2 py-1.5 text-sm"
            value={newInstance.scope}
            onChange={(e) => setNewInstance({ ...newInstance, scope: e.target.value })}
          >
            <option value="TERMINAL">Terminal</option>
            <option value="SHARED">Shared</option>
            <option value="OFF_AIRPORT">Off-airport</option>
          </select>
          {newInstance.scope === "TERMINAL" && (
            <input
              className="rounded-lg border border-border bg-surface px-2 py-1.5 text-sm"
              placeholder="Terminal (e.g. T1)"
              value={newInstance.terminal}
              onChange={(e) => setNewInstance({ ...newInstance, terminal: e.target.value })}
              required
            />
          )}
          <input
            className="rounded-lg border border-border bg-surface px-2 py-1.5 text-sm"
            placeholder="Organization (optional)"
            value={newInstance.organization}
            onChange={(e) => setNewInstance({ ...newInstance, organization: e.target.value })}
          />
          <button
            type="submit"
            disabled={createMutation.isPending}
            className="col-span-2 rounded-lg bg-accent px-3 py-1.5 text-sm font-medium text-white hover:bg-accent-strong disabled:opacity-50 sm:col-span-1"
          >
            Enable
          </button>
        </form>
        {createMutation.error && (
          <p className="mt-2 text-sm text-critical">{(createMutation.error as Error).message}</p>
        )}
      </div>

      <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
        <h2 className="mb-2 flex items-center gap-2 text-sm font-semibold text-ink">
          <Upload size={16} /> Bulk import (CSV)
        </h2>
        <p className="mb-2 text-xs text-ink-faint">
          Columns: source_code, scope, terminal, organization, service_mode. Preview validates every row without
          writing; only Apply commits, and re-applying the same file creates nothing more (idempotent).
        </p>
        <textarea
          className="w-full rounded-lg border border-border bg-surface p-2 font-mono text-xs"
          rows={4}
          value={csvText}
          onChange={(e) => setCsvText(e.target.value)}
        />
        <div className="mt-2 flex gap-2">
          <button
            onClick={() => previewMutation.mutate(csvText)}
            disabled={previewMutation.isPending}
            className="rounded-lg border border-border px-3 py-1.5 text-sm font-medium text-ink hover:bg-surface-sunken disabled:opacity-50"
          >
            Preview
          </button>
          <button
            onClick={() => applyMutation.mutate(csvText)}
            disabled={applyMutation.isPending || !importResult || importResult.applied}
            className="rounded-lg bg-accent px-3 py-1.5 text-sm font-medium text-white hover:bg-accent-strong disabled:opacity-50"
          >
            Apply
          </button>
        </div>

        {importResult && (
          <div className="mt-3 space-y-2 text-sm">
            <p className="text-ink-muted">
              {importResult.applied ? "Applied: " : "Preview: "}
              {importResult.created} would create, {importResult.unchanged} unchanged, {importResult.errorCount} errors.
            </p>
            {importResult.rows
              .filter((r) => r.error)
              .map((r) => (
                <div key={r.rowNumber} className="flex items-start gap-2 text-xs text-critical">
                  <AlertTriangle size={14} className="mt-0.5 shrink-0" />
                  Row {r.rowNumber} ({r.sourceCode}): {r.error}
                </div>
              ))}
          </div>
        )}
      </div>
    </section>
  );
}
