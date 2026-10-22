import "@testing-library/jest-dom/vitest";

// jsdom has no ResizeObserver — Recharts' ResponsiveContainer needs one to mount at all.
// No test exercised a Recharts chart directly until LiveFlightBoard.test.tsx; this is a
// minimal polyfill (no-op callback) sufficient for rendering/assertions, not real resize
// behavior.
if (typeof globalThis.ResizeObserver === "undefined") {
  globalThis.ResizeObserver = class ResizeObserver {
    observe() {}
    unobserve() {}
    disconnect() {}
  };
}
