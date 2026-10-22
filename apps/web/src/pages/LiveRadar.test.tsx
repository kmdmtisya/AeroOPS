import { screen, waitFor } from "@testing-library/react";
import { vi, describe, it, expect, afterEach } from "vitest";
import LiveRadar from "./LiveRadar";
import { renderWithProviders } from "../test-utils";
import type { LivePositionsView } from "../types";

const samplePositions: LivePositionsView = {
  positions: [
    {
      id: "333ca4a2",
      callsign: "SAS7679",
      flightNumber: "SK7679",
      registration: "EI-SIN",
      aircraftType: "A20N",
      airlineIcao: "SL",
      lat: 35.34722,
      lon: -7.90277,
      headingDegrees: 219,
      altitudeFt: 37000,
      groundSpeedKt: 440,
      verticalSpeedFpm: 64,
      originIcao: "ESSA",
      destinationIcao: "GCFV",
      lastUpdatedAt: "2026-10-22T11:34:58Z",
      eta: null,
      source: "ADSB",
    },
  ],
  enabled: true,
  hasCredentials: true,
  fetchedAt: "2026-10-22T11:35:00Z",
  bounds: "25.35,25.15,55.25,55.45",
};

describe("LiveRadar", () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("renders aircraft from GET /v1/live-positions and the sandbox-data warning", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: string | URL) => {
        const url = input.toString();
        if (url === "/v1/live-positions") {
          return new Response(JSON.stringify(samplePositions), { status: 200 });
        }
        throw new Error(`Unexpected fetch: ${url}`);
      })
    );

    renderWithProviders(<LiveRadar />);

    await waitFor(() => expect(screen.getByText("Live Aircraft Radar")).toBeInTheDocument());
    expect(screen.getByText(/1 aircraft/)).toBeInTheDocument();
    // "Sandbox" legitimately appears twice — the page's own warning banner, and the
    // plot's caption noting this aircraft sits outside the configured airport box.
    expect(screen.getAllByText(/Sandbox/).length).toBeGreaterThan(0);
    expect(screen.getByText("SAS7679")).toBeInTheDocument();
  });

  it("shows a disabled-feed state when the backend reports the feed is off", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: string | URL) => {
        const url = input.toString();
        if (url === "/v1/live-positions") {
          return new Response(
            JSON.stringify({ positions: [], enabled: false, hasCredentials: false, fetchedAt: null, bounds: null }),
            { status: 200 }
          );
        }
        throw new Error(`Unexpected fetch: ${url}`);
      })
    );

    renderWithProviders(<LiveRadar />);

    await waitFor(() => expect(screen.getByText(/feed is disabled/)).toBeInTheDocument());
  });
});
