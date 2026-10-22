import { AlertTriangle, CheckCircle2, Circle, Clock, PlaneLanding, PlaneTakeoff } from "lucide-react";
import { Badge, type BadgeTone } from "./Badge";
import type { IncidentStatus, RiskLevel } from "../types";

const LIFECYCLE_META: Record<string, { tone: BadgeTone; icon: JSX.Element; label: string }> = {
  SCHEDULED: { tone: "neutral", icon: <Clock size={12} />, label: "Scheduled" },
  INBOUND: { tone: "accent", icon: <PlaneLanding size={12} />, label: "Inbound" },
  ON_BLOCK: { tone: "accent", icon: <PlaneLanding size={12} />, label: "On block" },
  TURNAROUND: { tone: "warning", icon: <Circle size={12} />, label: "Turnaround" },
  READY: { tone: "success", icon: <CheckCircle2 size={12} />, label: "Ready" },
  OFF_BLOCK: { tone: "success", icon: <PlaneTakeoff size={12} />, label: "Off block" },
  CANCELLED: { tone: "critical", icon: <AlertTriangle size={12} />, label: "Cancelled" },
};

export function LifecycleBadge({ lifecycle }: { lifecycle: string }) {
  const meta = LIFECYCLE_META[lifecycle] ?? { tone: "neutral" as BadgeTone, icon: <Circle size={12} />, label: lifecycle };
  return (
    <Badge tone={meta.tone} icon={meta.icon}>
      {meta.label}
    </Badge>
  );
}

const RISK_META: Record<RiskLevel, { tone: BadgeTone; icon: JSX.Element }> = {
  LOW: { tone: "success", icon: <CheckCircle2 size={12} /> },
  MEDIUM: { tone: "warning", icon: <AlertTriangle size={12} /> },
  HIGH: { tone: "critical", icon: <AlertTriangle size={12} /> },
};

export function RiskBadge({ level, lowConfidence }: { level: RiskLevel; lowConfidence?: boolean }) {
  const meta = RISK_META[level];
  return (
    <Badge tone={meta.tone} icon={meta.icon}>
      {level}
      {lowConfidence ? " (low confidence)" : ""}
    </Badge>
  );
}

const INCIDENT_STATUS_META: Record<IncidentStatus, BadgeTone> = {
  OPEN: "critical",
  ASSIGNED: "warning",
  RESOLVED: "success",
};

export function IncidentStatusBadge({ status }: { status: IncidentStatus }) {
  return <Badge tone={INCIDENT_STATUS_META[status]}>{status}</Badge>;
}

export function StaleBadge() {
  return (
    <Badge tone="warning" icon={<AlertTriangle size={12} />}>
      Stale
    </Badge>
  );
}
