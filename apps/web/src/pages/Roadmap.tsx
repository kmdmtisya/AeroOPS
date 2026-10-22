import { Map } from "lucide-react";

const ROADMAP_ITEMS = [
  {
    title: "AI Operations Copilot (F09)",
    reason: "Gated on an external security review that has not happened (roadmap Phase 5, Gate G3).",
  },
  {
    title: "Mobile web task updates",
    reason: "Skipped in Phase 4 — the desktop dashboard covered the pilot use case; no mobile-specific need identified yet.",
  },
  {
    title: "Real alert routing / notifications",
    reason: "Skipped in Phase 4 — needs a real notification channel and a business decision about who gets paged.",
  },
  {
    title: "Connected live partner feed",
    reason: "This environment runs on SimulatedFeedScheduler's synthetic feed only; connecting a real feed is a Phase 4 roadmap item gated on partner access and G2 sign-off.",
  },
  {
    title: "Automatic stand allocation or external writeback",
    reason: "Explicitly out of scope for this roadmap — stand assignment is always human-initiated; AeroOps never writes back to AODB.",
  },
  {
    title: "Native mobile app",
    reason: "Explicitly out of scope for this roadmap.",
  },
];

export default function Roadmap() {
  return (
    <section className="max-w-2xl">
      <h1 className="mb-1 flex items-center gap-2 text-xl font-semibold text-ink">
        <Map size={20} /> Roadmap
      </h1>
      <p className="mb-4 text-sm text-ink-faint">
        Capabilities intentionally not built yet, and why — pulled from
        docs/AEROOPS_DEVELOPMENT_ROADMAP.md. None of these are presented as working features elsewhere in
        this portal.
      </p>
      <ul className="space-y-3">
        {ROADMAP_ITEMS.map((item) => (
          <li key={item.title} className="rounded-xl border border-dashed border-border bg-surface-raised p-4">
            <p className="font-medium text-ink">{item.title}</p>
            <p className="mt-1 text-sm text-ink-faint">{item.reason}</p>
          </li>
        ))}
      </ul>
    </section>
  );
}
