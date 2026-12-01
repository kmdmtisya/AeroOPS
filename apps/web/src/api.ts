import type {
  AirportInfo,
  AirportView,
  AllocationConflictBody,
  AllocationView,
  AssignIncidentRequest,
  AssignStandRequest,
  AuditEventView,
  CompleteTaskRequest,
  CreateIncidentRequest,
  CreateWorkAreaInstanceRequest,
  FlightAwareStatusView,
  FlightOpsDashboardView,
  FlightOpsQueryParams,
  FlightView,
  GenerateRequirementsResult,
  IncidentView,
  LivePositionsView,
  ProposeAllocationRequest,
  RecordActualSegmentRequest,
  ResourcePoolView,
  ResourceView,
  RiskView,
  StandAssignmentConflict,
  StandAssignmentView,
  StandView,
  TerminalResourceSummaryView,
  TurnaroundPairingView,
  TurnaroundView,
  VisitResourceView,
  WorkAreaImportResult,
  WorkAreaInstanceView,
  WorkAreaMasterView,
} from "./types";

export class ApiError extends Error {
  constructor(message: string, public readonly status: number, public readonly body?: unknown) {
    super(message);
  }
}

export class StandConflictError extends ApiError {
  constructor(public readonly conflicting: StandAssignmentView[]) {
    super("Stand assignment conflicts with an existing assignment", 409);
  }
}

/** Same "typed conflict subclass" convention as StandConflictError — reason/conflicting
 * come straight from the backend's AllocationResult.conflict(...) body. */
export class AllocationConflictError extends ApiError {
  constructor(public readonly reason: string, public readonly conflicting: AllocationView[]) {
    super(`Allocation conflict: ${reason}`, 409);
  }
}

let accessToken: string | null = null;

export function setAccessToken(token: string | null): void {
  accessToken = token;
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(path, {
    ...init,
    headers: {
      ...(accessToken ? { Authorization: `Bearer ${accessToken}` } : {}),
      ...(init?.body ? { "Content-Type": "application/json" } : {}),
      ...init?.headers,
    },
  });
  if (!response.ok) {
    const body = await response.json().catch(() => undefined);
    throw new ApiError(`${init?.method ?? "GET"} ${path} failed: ${response.status}`, response.status, body);
  }
  if (response.status === 204) return undefined as T;
  return response.json();
}

export function fetchFlights(): Promise<FlightView[]> {
  return request("/v1/flights");
}

export function fetchFlight(id: string): Promise<FlightView> {
  return request(`/v1/flights/${id}`);
}

export function fetchFlightRisk(flightLegId: string): Promise<RiskView> {
  return request(`/v1/flights/${flightLegId}/risk`);
}

/** A GET request with one query param per id stops being safe well before any server's
 * actual URL/header-length limit — found live once this tenant's real+simulated+radar
 * flight count passed ~3,600 (414 Request-URI Too Large from both /v1/risk and
 * /v1/turnarounds on the Overview page). Both endpoints already treat a missing filter as
 * "every flight in the tenant" (see their own backend doc comments), so past this count the
 * client just omits the filter and gets everything instead of building an oversized URL. */
const MAX_BATCH_IDS_IN_QUERY_STRING = 150;

/** Batch counterpart to fetchFlightRisk — one call for a whole set of flights instead of
 * one per flight. No flightIds means "every flight in the tenant" (backend default). */
export function fetchRiskBatch(flightIds: string[]): Promise<Record<string, RiskView>> {
  if (flightIds.length === 0) return Promise.resolve({});
  if (flightIds.length > MAX_BATCH_IDS_IN_QUERY_STRING) return request("/v1/risk");
  const params = new URLSearchParams();
  for (const id of flightIds) params.append("flightIds", id);
  return request(`/v1/risk?${params.toString()}`);
}

export function fetchIncidents(): Promise<IncidentView[]> {
  return request("/v1/incidents");
}

export function createIncident(body: CreateIncidentRequest): Promise<IncidentView> {
  return request("/v1/incidents", { method: "POST", body: JSON.stringify(body) });
}

export function assignIncident(id: string, body: AssignIncidentRequest): Promise<IncidentView> {
  return request(`/v1/incidents/${id}/assign`, { method: "POST", body: JSON.stringify(body) });
}

export function resolveIncident(id: string): Promise<IncidentView> {
  return request(`/v1/incidents/${id}/resolve`, { method: "POST" });
}

export function fetchStandBoard(date: string): Promise<StandAssignmentView[]> {
  return request(`/v1/stands/board?date=${encodeURIComponent(date)}`);
}

export async function assignStand(body: AssignStandRequest): Promise<StandAssignmentView> {
  try {
    return await request<StandAssignmentView>("/v1/stand-assignments", { method: "POST", body: JSON.stringify(body) });
  } catch (err) {
    if (err instanceof ApiError && err.status === 409) {
      const conflict = err.body as StandAssignmentConflict;
      throw new StandConflictError(conflict.conflicting);
    }
    throw err;
  }
}

export function fetchTurnaroundForFlight(flightLegId: string): Promise<TurnaroundView | null> {
  return request<TurnaroundView>(`/v1/flights/${flightLegId}/turnarounds`).catch((err) => {
    if (err instanceof ApiError && err.status === 404) return null;
    throw err;
  });
}

/** Batch counterpart to fetchTurnaroundForFlight — one call for a whole set of flights
 * instead of one per flight. A flight with no turnaround is simply absent from the map.
 * Past MAX_BATCH_IDS_IN_QUERY_STRING, omits the filter instead of building an oversized
 * URL — the backend now treats a missing filter the same as fetchRiskBatch's endpoint does
 * (every turnaround in the tenant), not the empty-map result it used to return. */
export function fetchTurnaroundBatch(flightIds: string[]): Promise<Record<string, TurnaroundView>> {
  if (flightIds.length === 0) return Promise.resolve({});
  if (flightIds.length > MAX_BATCH_IDS_IN_QUERY_STRING) return request("/v1/turnarounds");
  const params = new URLSearchParams();
  for (const id of flightIds) params.append("flightIds", id);
  return request(`/v1/turnarounds?${params.toString()}`);
}

export function createTurnaround(flightLegId: string): Promise<TurnaroundView> {
  return request(`/v1/flights/${flightLegId}/turnarounds`, { method: "POST" });
}

export function completeTask(turnaroundId: string, taskId: string, body: CompleteTaskRequest): Promise<TurnaroundView> {
  return request(`/v1/turnarounds/${turnaroundId}/tasks/${taskId}/complete`, {
    method: "POST",
    body: JSON.stringify(body),
  });
}

export function fetchAirport(): Promise<AirportView> {
  return request("/v1/airport");
}

/** City/name/country enrichment for arbitrary airport codes — backs the Live Flight
 * Board's Departures/Arrivals tiles. */
export function fetchAirportReference(codes: string[]): Promise<Record<string, AirportInfo>> {
  if (codes.length === 0) return Promise.resolve({});
  const params = new URLSearchParams();
  for (const code of codes) params.append("codes", code);
  return request(`/v1/airports/reference?${params.toString()}`);
}

export function fetchStands(): Promise<StandView[]> {
  return request("/v1/stands");
}

export function fetchStandAssignmentsForStand(standId: string): Promise<StandAssignmentView[]> {
  return request(`/v1/stands/${standId}/assignments`);
}

export function fetchStandAssignmentsForFlight(flightLegId: string): Promise<StandAssignmentView[]> {
  return request(`/v1/flights/${flightLegId}/stand-assignments`);
}

export function fetchFlightAudit(flightLegId: string): Promise<AuditEventView[]> {
  return request(`/v1/flights/${flightLegId}/audit`);
}

export function fetchTurnaroundPairings(airportIcao?: string): Promise<TurnaroundPairingView[]> {
  return request(`/v1/turnaround-pairings${airportIcao ? `?airport=${encodeURIComponent(airportIcao)}` : ""}`);
}

export function confirmTurnaroundPairing(id: string): Promise<TurnaroundPairingView> {
  return request(`/v1/turnaround-pairings/${id}/confirm`, { method: "POST" });
}

export function rejectTurnaroundPairing(id: string): Promise<TurnaroundPairingView> {
  return request(`/v1/turnaround-pairings/${id}/reject`, { method: "POST" });
}

export function unlinkTurnaroundPairing(id: string): Promise<TurnaroundPairingView> {
  return request(`/v1/turnaround-pairings/${id}/unlink`, { method: "POST" });
}

export function fetchFlightAwareStatus(): Promise<FlightAwareStatusView> {
  return request("/v1/admin/flightaware/status");
}

export function triggerFlightAwareSync(): Promise<FlightAwareStatusView> {
  return request("/v1/admin/flightaware/sync", { method: "POST" });
}

export function fetchLivePositions(): Promise<LivePositionsView> {
  return request("/v1/live-positions");
}

export function fetchFlightOpsDashboard(params: FlightOpsQueryParams = {}): Promise<FlightOpsDashboardView> {
  const search = new URLSearchParams();
  if (params.direction) search.set("direction", params.direction);
  if (params.rangeStart) search.set("rangeStart", params.rangeStart);
  if (params.rangeEnd) search.set("rangeEnd", params.rangeEnd);
  if (params.airline) search.set("airline", params.airline);
  if (params.terminal) search.set("terminal", params.terminal);
  if (params.city) search.set("city", params.city);
  if (params.status) search.set("status", params.status);
  const query = search.toString();
  return request(`/v1/dashboard/flight-ops${query ? `?${query}` : ""}`);
}


// --- Terminal Work Areas & Aircraft Resource Allocation (Phase 10) ---

export function fetchWorkAreaCatalogue(): Promise<WorkAreaMasterView[]> {
  return request("/v1/workareas/catalogue");
}

export function fetchWorkAreaInstances(): Promise<WorkAreaInstanceView[]> {
  return request("/v1/workareas/instances");
}

export function createWorkAreaInstance(body: CreateWorkAreaInstanceRequest): Promise<WorkAreaInstanceView> {
  return request("/v1/workareas/instances", { method: "POST", body: JSON.stringify(body) });
}

export function setWorkAreaInstanceActive(id: string, active: boolean): Promise<WorkAreaInstanceView> {
  return request(`/v1/workareas/instances/${id}/active?active=${active}`, { method: "POST" });
}

export function previewWorkAreaImport(csv: string): Promise<WorkAreaImportResult> {
  return request("/v1/workareas/instances/import/preview", {
    method: "POST",
    headers: { "Content-Type": "text/plain" },
    body: csv,
  });
}

export function applyWorkAreaImport(csv: string): Promise<WorkAreaImportResult> {
  return request("/v1/workareas/instances/import/apply", {
    method: "POST",
    headers: { "Content-Type": "text/plain" },
    body: csv,
  });
}

export function fetchVisitResources(flightLegId: string): Promise<VisitResourceView> {
  return request(`/v1/visits/${flightLegId}/resources`);
}

export function acknowledgeVisitDrift(flightLegId: string): Promise<{ acknowledged: boolean }> {
  return request(`/v1/visits/${flightLegId}/acknowledge`, { method: "POST" });
}

export function generateRequirements(
  flightLegId: string,
  aircraftCategory: string,
  serviceType: string,
): Promise<GenerateRequirementsResult> {
  const params = new URLSearchParams({ aircraftCategory, serviceType });
  return request(`/v1/visits/${flightLegId}/requirements/generate?${params.toString()}`, { method: "POST" });
}

export async function proposeAllocation(
  flightLegId: string,
  body: ProposeAllocationRequest,
): Promise<AllocationView> {
  try {
    return await request<AllocationView>(`/v1/visits/${flightLegId}/allocations`, {
      method: "POST",
      body: JSON.stringify(body),
    });
  } catch (err) {
    if (err instanceof ApiError && err.status === 409) {
      const conflict = err.body as AllocationConflictBody;
      throw new AllocationConflictError(conflict.reason, conflict.conflicting);
    }
    throw err;
  }
}

function allocationAction(id: string, action: string, body?: unknown): Promise<AllocationView> {
  return request(`/v1/visits/allocations/${id}/${action}`, {
    method: "POST",
    body: body !== undefined ? JSON.stringify(body) : undefined,
  });
}

export const approveAllocation = (id: string) => allocationAction(id, "approve");
export const acceptAllocation = (id: string) => allocationAction(id, "accept");
export const startAllocation = (id: string) => allocationAction(id, "start");
export const pauseAllocation = (id: string) => allocationAction(id, "pause");
export const resumeAllocation = (id: string) => allocationAction(id, "resume");
export const completeAllocation = (id: string) => allocationAction(id, "complete");
export const noShowAllocation = (id: string) => allocationAction(id, "no-show");
export const cancelAllocation = (id: string, reason: string) => allocationAction(id, "cancel", { reason });

export function recordActualSegment(allocationId: string, body: RecordActualSegmentRequest) {
  return request(`/v1/visits/allocations/${allocationId}/actual-segments`, {
    method: "POST",
    body: JSON.stringify(body),
  });
}

export function fetchTerminalResourceSummary(terminal: string, date: string): Promise<TerminalResourceSummaryView> {
  const params = new URLSearchParams({ date });
  return request(`/v1/terminals/${encodeURIComponent(terminal)}/resource-summary?${params.toString()}`);
}


export function fetchResources(): Promise<ResourceView[]> {
  return request("/v1/resources");
}

export function fetchResourcePools(workAreaInstanceId?: string): Promise<ResourcePoolView[]> {
  const query = workAreaInstanceId ? `?workAreaInstanceId=${encodeURIComponent(workAreaInstanceId)}` : "";
  return request(`/v1/resource-pools${query}`);
}
