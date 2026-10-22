import type { ReactNode } from "react";

export type BadgeTone = "neutral" | "accent" | "warning" | "critical" | "success";

const TONE_CLASSES: Record<BadgeTone, string> = {
  neutral: "bg-surface-sunken text-ink-muted border-border",
  accent: "bg-accent-soft text-accent-strong border-accent/30",
  warning: "bg-warning-soft text-warning border-warning/40",
  critical: "bg-critical-soft text-critical border-critical/40",
  success: "bg-success-soft text-success border-success/40",
};

export function Badge({
  tone = "neutral",
  icon,
  children,
}: {
  tone?: BadgeTone;
  icon?: ReactNode;
  children: ReactNode;
}) {
  return (
    <span
      className={`inline-flex items-center gap-1 rounded-full border px-2 py-0.5 text-xs font-medium ${TONE_CLASSES[tone]}`}
    >
      {icon}
      {children}
    </span>
  );
}
