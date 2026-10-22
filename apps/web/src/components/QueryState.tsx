import { AlertCircle, Inbox, Loader2 } from "lucide-react";
import type { ReactNode } from "react";

export function LoadingState({ label = "Loading…" }: { label?: string }) {
  return (
    <div className="flex items-center gap-2 py-8 text-sm text-ink-muted">
      <Loader2 size={16} className="animate-spin motion-reduce:animate-none" />
      {label}
    </div>
  );
}

export function ErrorState({ message }: { message: string }) {
  return (
    <div
      role="alert"
      className="flex items-center gap-2 rounded-lg border border-critical/40 bg-critical-soft px-4 py-3 text-sm text-critical"
    >
      <AlertCircle size={16} />
      {message}
    </div>
  );
}

export function EmptyState({ message, children }: { message: string; children?: ReactNode }) {
  return (
    <div className="flex flex-col items-center gap-2 rounded-lg border border-dashed border-border px-4 py-8 text-center text-sm text-ink-faint">
      <Inbox size={20} />
      <p>{message}</p>
      {children}
    </div>
  );
}

/** For a metric whose denominator is zero / data isn't captured — per the portal
 * spec's own instruction to explain missing data rather than render a misleading
 * zero. Used by KPI cards and charts, not just empty lists. */
export function NoDataNote({ reason }: { reason: string }) {
  return <p className="text-xs italic text-ink-faint">No data — {reason}</p>;
}
