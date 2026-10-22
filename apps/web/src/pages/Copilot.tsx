import { ShieldAlert, Sparkles } from "lucide-react";

const SUGGESTED_QUESTIONS = [
  "Which flights currently have delay-risk warnings?",
  "What is blocking this turnaround?",
  "Which stands have overlapping assignments?",
  "Which tasks are overdue?",
];

export default function Copilot() {
  const enabled = import.meta.env.VITE_FEATURE_COPILOT === "true";

  return (
    <section className="mx-auto max-w-2xl">
      <h1 className="mb-4 flex items-center gap-2 text-xl font-semibold text-ink">
        <Sparkles size={20} /> AI Operations Copilot
      </h1>

      {!enabled && (
        <div className="mb-6 flex items-start gap-3 rounded-xl border border-warning/40 bg-warning-soft p-4 text-sm text-warning">
          <ShieldAlert size={18} className="mt-0.5 shrink-0" />
          <div>
            <p className="font-medium">Not available — pending security review (F09)</p>
            <p className="mt-1 text-ink-muted">
              The roadmap gates the read-only operational copilot on an external security review that has
              not yet happened. No backend call is made from this page, and no answer is fabricated.
            </p>
          </div>
        </div>
      )}

      <div className="rounded-xl border border-border bg-surface-raised p-4 shadow-card dark:shadow-card-dark">
        <h2 className="mb-2 text-sm font-semibold text-ink">What it will do, once approved</h2>
        <p className="mb-3 text-sm text-ink-muted">
          A fixed catalog of read-only, cited operational queries, scoped to the requesting user's own
          permissions. Every answer will show its supporting records, timestamps and freshness — advisory
          only, never an autonomous action.
        </p>
        <ul className="space-y-2">
          {SUGGESTED_QUESTIONS.map((q) => (
            <li key={q} className="rounded-lg border border-dashed border-border px-3 py-2 text-sm text-ink-faint">
              {q}
            </li>
          ))}
        </ul>
      </div>
    </section>
  );
}
