// Mirrors com.aeroops.flights.FlightView on the API side. Fields from airlineName onward
// were added for the FlightAware AeroAPI adapter (see
// docs/AEROOPS_EXECUTION_PLAN_PHASE7.md) and are null/empty whenever the flight's actual
// source doesn't carry them — render as an explicit "not provided by source" state, never
// a fabricated value, per this project's established convention (see e.g. StandDiagram's
// per-flight "Aircraft type — not provided by source" fallback).
export interface FlightView {
  id: string;
  carrier: string;
  flightNumber: string;
  serviceDate: string;
  origin: string;
  destination: string;
  scheduledOnBlock: string | null;
  estimatedOnBlock: string | null;
  actualOnBlock: string | null;
  scheduledOffBlock: string | null;
  estimatedOffBlock: string | null;
  actualOffBlock: string | null;
  lifecycle: string;
  sourceSystem: string;
  updatedAt: string;
  airlineName: string | null;
  airlineIata: string | null;
  airlineIcao: string | null;
  callsign: string | null;
  codeshares: string[];
  aircraftRegistration: string | null;
  aircraftType: string | null;
  originTerminal: string | null;
  destinationTerminal: string | null;
  originGate: string | null;
  destinationGate: string | null;
  scheduledTakeoff: string | null;
  estimatedTakeoff: string | null;
  actualTakeoff: string | null;
  scheduledLanding: string | null;
  estimatedLanding: string | null;
  actualLanding: string | null;
  providerStatus: string | null;
  cancelled: boolean;
  diverted: boolean;
}

// Mirrors com.aeroops.radar.LivePositionView/LivePositionsView — a read-only, on-demand
// proxy for live aircraft positions (Flightradar24 API), independent of flight_leg/every
// other feed. See docs/AEROOPS_EXECUTION_PLAN_PHASE9.md.
export interface LivePositionView {
  id: string;
  callsign: string | null;
  flightNumber: string | null;
  registration: string | null;
  aircraftType: string | null;
  airlineIcao: string | null;
  lat: number;
  lon: number;
  headingDegrees: number | null;
  altitudeFt: number | null;
  groundSpeedKt: number | null;
  verticalSpeedFpm: number | null;
  originIcao: string | null;
  destinationIcao: string | null;
  lastUpdatedAt: string | null;
  eta: string | null;
  source: string | null;
}

export interface LivePositionsView {
  positions: LivePositionView[];
  enabled: boolean;
  hasCredentials: boolean;
  fetchedAt: string | null;
  bounds: string | null;
}

// Mirrors com.aeroops.incidents.IncidentView / CreateIncidentRequest / AssignIncidentRequest.
export type IncidentStatus = "OPEN" | "ASSIGNED" | "RESOLVED";

export interface IncidentView {
  id: string;
  flightLegId: string | null;
  standId: string | null;
  category: string;
  status: IncidentStatus;
  owner: string | null;
  description: string;
  openedAt: string;
  resolvedAt: string | null;
}

export interface CreateIncidentRequest {
  category: string;
  description: string;
  flightLegId: string | null;
  standId: string | null;
}

export interface AssignIncidentRequest {
  owner: string;
}

// Mirrors com.aeroops.stands.StandAssignmentView / AssignStandRequest.
export type StandAssignmentStatus = "ACTIVE" | "CANCELLED";

export interface StandAssignmentView {
  id: string;
  flightLegId: string;
  standId: string;
  windowStart: string;
  windowEnd: string;
  status: StandAssignmentStatus;
  override: boolean;
}

export interface AssignStandRequest {
  flightLegId: string;
  standId: string;
  windowStart: string;
  windowEnd: string;
  override: boolean;
}

export interface StandAssignmentConflict {
  conflicting: StandAssignmentView[];
}

// Mirrors com.aeroops.turnarounds.TurnaroundView / TaskView / TaskRevisionView / CompleteTaskRequest.
export type TaskStatus = "PENDING" | "COMPLETE";

export interface TaskRevisionView {
  actor: string;
  actualAt: string;
  recordedAt: string;
}

export interface TaskView {
  id: string;
  name: string;
  sequence: number;
  status: TaskStatus;
  revisions: TaskRevisionView[];
}

export interface TurnaroundView {
  id: string;
  flightLegId: string;
  templateName: string;
  tasks: TaskView[];
}

export interface CompleteTaskRequest {
  actualAt: string;
}

// Mirrors com.aeroops.risk.RiskView / RiskReason / RiskLevel.
export type RiskLevel = "LOW" | "MEDIUM" | "HIGH";

export interface RiskReason {
  field: string;
  thresholdBreached: string;
  actualValue: string;
  explanation: string;
}

export interface RiskView {
  level: RiskLevel;
  reasons: RiskReason[];
  lowConfidence: boolean;
}

// Mirrors com.aeroops.airport.AirportView.
export interface AirportView {
  id: string;
  icaoCode: string | null;
  iataCode: string | null;
  name: string;
  timezone: string;
}

// Mirrors com.aeroops.stands.StandView.
export interface StandView {
  id: string;
  code: string;
  terminal: string | null;
}

// Mirrors com.aeroops.audit.AuditEventView.
export interface AuditEventView {
  id: string;
  actor: string;
  action: string;
  target: string;
  beforeRef: string | null;
  afterRef: string | null;
  occurredAt: string;
}

// Mirrors com.aeroops.turnarounds.TurnaroundPairingView. See
// docs/AEROOPS_EXECUTION_PLAN_PHASE7.md — a new domain concept linking an inbound flight
// to a subsequent outbound flight of the same aircraft, so real turnaround duration can
// be computed. actualDurationMinutes is null until both flights have an actual on/off-block
// time; unavailableReason then names exactly what's missing, per this project's "never
// fabricate, explain missing data instead" rule.
export type TurnaroundPairingStatus = "PROPOSED" | "CONFIRMED" | "REJECTED" | "UNLINKED";

export interface TurnaroundPairingView {
  id: string;
  inboundFlightId: string;
  outboundFlightId: string;
  aircraftRegistration: string;
  airportIcao: string;
  status: TurnaroundPairingStatus;
  confirmedBy: string | null;
  confirmedAt: string | null;
  actualDurationMinutes: number | null;
  unavailableReason: string | null;
}

// Mirrors com.aeroops.feed.flightaware.FlightAwareStatusView — never includes the API key.
export interface FlightAwareStatusView {
  enabled: boolean;
  hasCredentials: boolean;
  airportIcao: string;
  pollIntervalMs: number;
  importWindowHours: number;
  lastSuccessfulSyncAt: string | null;
  lastErrorMessage: string | null;
  syncInProgress: boolean;
}

// Mirrors com.aeroops.flightops.FlightOpsDashboardView and nested records — the "Live
// Flight Board" (docs/AEROOPS_EXECUTION_PLAN_PHASE8.md) aggregate response. Every formula
// behind these numbers lives server-side in FlightOpsMetricsService; this page only
// renders what it's given.
export type FlightOpsDirection = "ARRIVAL" | "DEPARTURE" | "ALL";
export type FlightOpsStatusFilter = "ALL" | "CANCELLED" | "DIVERTED";

export interface FlightOpsAirportSummary {
  icaoCode: string | null;
  iataCode: string | null;
  name: string;
  timezone: string;
}

// onTimePercent is null ("Not available") whenever eligibleCount is 0 — never render a
// fabricated 0%/100%. validTimeCoveragePercent shows how much of the cohort actually had
// the times needed to compute this, so a 100%-of-2-flights result reads as thin.
export interface FlightOpsOtpResult {
  onTimePercent: number | null;
  onTimeCount: number;
  eligibleCount: number;
  cohortSizeExcludingCancelledDiverted: number;
  validTimeCoveragePercent: number | null;
  provisional: boolean;
}

export interface FlightOpsKpiSummary {
  scheduledArrivals: number;
  scheduledDepartures: number;
  arrivalOtp: FlightOpsOtpResult;
  departureOtp: FlightOpsOtpResult;
  flightsWithCurrentDelayIndication: number;
  cancelledOrDivertedCount: number;
}

export interface FlightOpsHourlyTrafficPoint {
  hour: number;
  scheduledArrivals: number;
  scheduledDepartures: number;
  actualArrivals: number;
  actualDepartures: number;
}

export interface FlightOpsDelayDistribution {
  earlyOrOnSchedule: number;
  oneTo14: number;
  fifteenTo29: number;
  thirtyTo59: number;
  sixtyPlus: number;
  missing: number;
}

export interface FlightOpsOtpTrendPoint {
  bucketStart: string;
  label: string;
  arrivalOtp: FlightOpsOtpResult;
  departureOtp: FlightOpsOtpResult;
}

export interface FlightOpsRouteInsightEntry {
  icaoCode: string;
  iataCode: string | null;
  name: string | null;
  city: string | null;
  country: string | null;
  flightCount: number;
}

export type FlightOpsExceptionSeverity = "CRITICAL" | "WARNING" | "CANCELLED" | "DIVERTED" | "STALE" | "MISSING_TIME";

export interface FlightOpsExceptionEntry {
  flightId: string;
  carrier: string;
  flightNumber: string;
  origin: string;
  destination: string;
  severity: FlightOpsExceptionSeverity;
  actualDelayMinutes: number | null;
  expectedDelayMinutes: number | null;
  sourceSystem: string;
  stale: boolean;
  reason: string | null;
}

// Mirrors com.aeroops.airport.reference.AirportInfo — a code absent from the app's static
// reference table resolves with every field but icaoCode null, never a fabricated guess.
export interface AirportInfo {
  icaoCode: string;
  iataCode: string | null;
  name: string | null;
  city: string | null;
  country: string | null;
}

export interface FlightOpsDashboardView {
  airport: FlightOpsAirportSummary;
  generatedAt: string;
  rangeStart: string;
  rangeEnd: string;
  sourceSystemsPresent: string[];
  kpis: FlightOpsKpiSummary;
  hourlyTraffic: FlightOpsHourlyTrafficPoint[];
  actualDelayDistribution: FlightOpsDelayDistribution;
  expectedDelayDistribution: FlightOpsDelayDistribution;
  otpTrend: FlightOpsOtpTrendPoint[];
  topOriginsForArrivals: FlightOpsRouteInsightEntry[];
  topDestinationsForDepartures: FlightOpsRouteInsightEntry[];
  exceptions: FlightOpsExceptionEntry[];
}

export interface FlightOpsQueryParams {
  direction?: FlightOpsDirection;
  rangeStart?: string;
  rangeEnd?: string;
  airline?: string;
  terminal?: string;
  city?: string;
  status?: FlightOpsStatusFilter;
}


// --- Terminal Work Areas & Aircraft Resource Allocation (Phase 10) ---
// Mirrors com.aeroops.workarea / com.aeroops.resourcing on the API side. See
// docs/AEROOPS_EXECUTION_PLAN_PHASE10.md. Most work-area display labels/meanings remain
// UNVERIFIED business vocabulary — render descriptionStatus visibly, never imply more
// certainty than the backend actually has.

export interface WorkAreaMasterView {
  id: string;
  sourceCode: string;
  displayLabel: string;
  aliases: string | null;
  descriptionStatus: "PROPOSED" | "UNVERIFIED" | "CONFIRMED";
  active: boolean;
  effectiveFrom: string;
  effectiveTo: string | null;
}

export interface WorkAreaCapabilityView {
  id: string;
  roleOrType: string;
  resourceKind: "PERSON" | "EQUIPMENT";
  serviceMode: string | null;
}

export interface WorkAreaInstanceView {
  id: string;
  masterId: string;
  sourceCode: string;
  displayLabel: string;
  scope: "TERMINAL" | "SHARED" | "OFF_AIRPORT";
  terminal: string | null;
  organization: string | null;
  serviceMode: string | null;
  active: boolean;
  effectiveFrom: string;
  effectiveTo: string | null;
  capabilities: WorkAreaCapabilityView[];
}

export interface CreateWorkAreaInstanceRequest {
  sourceCode: string;
  scope: "TERMINAL" | "SHARED" | "OFF_AIRPORT";
  terminal?: string | null;
  organization?: string | null;
  serviceMode?: string | null;
}

export interface WorkAreaImportRowResult {
  rowNumber: number;
  sourceCode: string | null;
  scope: string | null;
  terminal: string | null;
  organization: string | null;
  serviceMode: string | null;
  error: string | null;
  wouldCreate: boolean;
}

export interface WorkAreaImportResult {
  applied: boolean;
  created: number;
  unchanged: number;
  errorCount: number;
  rows: WorkAreaImportRowResult[];
}

export type AllocationMode = "NAMED" | "POOL";
export type ServiceLocation = "AT_STAND" | "AT_GATE" | "TERMINAL" | "CENTRALIZED" | "OFF_AIRPORT";
export type AllocationStatus =
  | "DRAFT"
  | "PROPOSED"
  | "APPROVED"
  | "ACCEPTED"
  | "IN_PROGRESS"
  | "PAUSED"
  | "COMPLETED"
  | "CANCELLED"
  | "NO_SHOW";

export interface RequirementView {
  id: string;
  workAreaInstanceId: string;
  roleOrType: string;
  quantity: number;
  windowStart: string;
  windowEnd: string;
  templateVersion: number | null;
}

export interface AllocationView {
  id: string;
  visitId: string;
  requirementId: string | null;
  workAreaInstanceId: string;
  roleOrType: string | null;
  mode: AllocationMode;
  resourceId: string | null;
  resourceName: string | null;
  poolId: string | null;
  poolQuantity: number | null;
  fulfillsPoolAllocationId: string | null;
  windowStart: string;
  windowEnd: string;
  serviceLocation: ServiceLocation;
  status: AllocationStatus;
  owner: string | null;
  cancelReason: string | null;
  version: number;
}

export interface ProposeAllocationRequest {
  requirementId?: string | null;
  workAreaInstanceId: string;
  mode: AllocationMode;
  resourceId?: string | null;
  fulfillsPoolAllocationId?: string | null;
  poolId?: string | null;
  poolQuantity?: number | null;
  windowStart: string;
  windowEnd: string;
  serviceLocation: ServiceLocation;
}

export interface AllocationConflictBody {
  reason: string;
  conflicting: AllocationView[];
}

export interface ActualDeploymentSegmentView {
  id: string;
  allocationId: string;
  actualStart: string;
  actualEnd: string | null;
  ongoing: boolean;
  confirmationSource: string;
  serviceLocation: ServiceLocation;
  standAssignmentId: string | null;
  unattributed: boolean;
}

export interface RecordActualSegmentRequest {
  actualStart: string;
  actualEnd?: string | null;
  confirmationSource: string;
  serviceLocation: ServiceLocation;
  standAssignmentId?: string | null;
}

export interface WorkAreaMetricsView {
  workAreaInstanceId: string;
  roleOrType: string;
  required: number;
  assigned: number;
  actual: number;
  coveragePercent: number | null;
  shortfall: number;
}

export interface VisitAggregateMetricsView {
  windowStart: string;
  windowEnd: string;
  asOf: string;
  distinctPeopleCount: number;
  staffHours: number;
  provisional: boolean;
  namedEquipmentUnitsByType: Record<string, number>;
  actualStaffingCompletenessPercent: number | null;
}

export interface VisitResourceView {
  visitId: string;
  flightLegId: string;
  pairingId: string | null;
  aircraftRegistration: string | null;
  lifecycle: "OPEN" | "CLOSED";
  needsImpactReview: boolean;
  standHistory: StandAssignmentView[];
  requirements: RequirementView[];
  allocations: AllocationView[];
  actualSegments: ActualDeploymentSegmentView[];
  metricsByWorkArea: WorkAreaMetricsView[];
  aggregate: VisitAggregateMetricsView;
  asOf: string;
}

export interface GenerateRequirementsResult {
  created: RequirementView[];
  skippedTemplates: string[];
}

export interface HourlyDemandCapacityPointView {
  hourStart: string;
  requiredCount: number;
  assignedCount: number;
}

export interface RankedAtRiskVisitView {
  flightLegId: string;
  visitId: string;
  totalShortfall: number;
  needsImpactReview: boolean;
}

/** One aircraft visit's required/assigned/actual/shortfall for one specific work area/role —
 * the drill-down row behind a terminal tile's work-area dropdown. */
export interface WorkAreaVisitEntryView {
  workAreaInstanceId: string;
  visitId: string;
  flightLegId: string;
  roleOrType: string;
  required: number;
  assigned: number;
  actual: number;
  shortfall: number;
}

export interface TerminalResourceSummaryView {
  terminal: string;
  date: string;
  asOf: string;
  byWorkArea: WorkAreaMetricsView[];
  hourlySeries: HourlyDemandCapacityPointView[];
  atRiskVisits: RankedAtRiskVisitView[];
  namedEquipmentUnitsByType: Record<string, number>;
  /** Keyed by work-area-instance id. */
  visitsByWorkArea: Record<string, WorkAreaVisitEntryView[]>;
}


export interface ResourceView {
  id: string;
  kind: "PERSON" | "EQUIPMENT";
  organization: string | null;
  roleOrType: string;
  displayName: string;
  qualifications: string | null;
  qualificationExpiry: string | null;
  homeWorkAreaInstanceId: string | null;
  active: boolean;
}

export interface ResourcePoolView {
  id: string;
  workAreaInstanceId: string;
  roleOrType: string;
  capacity: number;
  availabilityStart: string;
  availabilityEnd: string;
}
