/** No real airline logo asset exists anywhere in this repo or request — this renders a
 * text-fallback "logo" (initials in a colored circle, derived deterministically from the
 * carrier code) rather than fabricating or fetching a real brand image. */
export function AirlineBadge({ carrier, airlineName }: { carrier: string; airlineName: string | null }) {
  const initials = carrier.slice(0, 2).toUpperCase();
  const hue = hashHue(carrier);

  return (
    <span className="inline-flex items-center gap-2">
      <span
        className="flex h-6 w-6 shrink-0 items-center justify-center rounded-full text-[10px] font-semibold text-white"
        style={{ backgroundColor: `hsl(${hue}, 55%, 42%)` }}
        aria-hidden
      >
        {initials}
      </span>
      <span className="truncate">{airlineName ?? carrier}</span>
    </span>
  );
}

function hashHue(code: string): number {
  let hash = 0;
  for (let i = 0; i < code.length; i++) hash = (hash * 31 + code.charCodeAt(i)) % 360;
  return hash;
}
