import { screen, waitFor } from "@testing-library/react";
import { vi, describe, it, expect, beforeEach, afterEach } from "vitest";
import LiveFlightBoard from "./LiveFlightBoard";
import { renderWithProviders } from "../test-utils";
import type { FlightOpsDashboardView, FlightView } from "../types";

const sampleFlight: FlightView = {
  id: "f1",
  carrier: "UAE",
  flightNumber: "202",
  serviceDate: "2026-10-21",
  origin: "EGLL",
  destination: "OMDB",
  scheduledOnBlock: "2026-10-21T10:00:00Z",
  estimatedOnBlock: null,
  actualOnBlock: "2026-10-21T10:05:00Z",
  scheduledOffBlock: null,
  estimatedOffBlock: null,
  actualOffBlock: null,
  lifecycle: "ON_BLOCK",
  sourceSystem: "OPENSKY_NETWORK",
  updatedAt: "2026-10-21T10:05:00Z",
  airlineName: "Emirates",
  airlineIata: "EK",
  airlineIcao: "UAE",
  callsign: "UAE202",
  codeshares: [],
  aircraftRegistration: "A6-ABC",
  aircraftType: "B77W",
  originTerminal: null,
  destinationTerminal: "3",
  originGate: null,
  destinationGate: "A10",
  scheduledTakeoff: null,
  estimatedTakeoff: null,
  actualTakeoff: null,
  scheduledLanding: null,
  estimatedLanding: null,
  actualLanding: null,
  providerStatus: null,
  cancelled: false,
  diverted: false,
};

const sampleDashboard: FlightOpsDashboardView = {
  airport: { icaoCode: "OMDB", iataCode: "DXB", name: "Dubai International Airport", timezone: "Asia/Dubai" },
  generatedAt: "2026-10-21T10:10:00Z",
  rangeStart: "2026-10-20T20:00:00Z",
  rangeEnd: "2026-10-21T20:00:00Z",
  sourceSystemsPresent: ["OPENSKY_NETWORK"],
  kpis: {
    scheduledArrivals: 1,
    scheduledDepartures: 0,
    arrivalOtp: {
      onTimePercent: 100,
      onTimeCount: 1,
      eligibleCount: 1,
      cohortSizeExcludingCancelledDiverted: 1,
      validTimeCoveragePercent: 100,
      provisional: true,
    },
    departureOtp: {
      onTimePercent: null,
      onTimeCount: 0,
      eligibleCount: 0,
      cohortSizeExcludingCancelledDiverted: 0,
      validTimeCoveragePercent: null,
      provisional: true,
    },
    flightsWithCurrentDelayIndication: 0,
    cancelledOrDivertedCount: 0,
  },
  hourlyTraffic: Array.from({ length: 24 }, (_, hour) => ({
    hour,
    scheduledArrivals: hour === 10 ? 1 : 0,
    scheduledDepartures: 0,
    actualArrivals: hour === 10 ? 1 : 0,
    actualDepartures: 0,
  })),
  actualDelayDistribution: { earlyOrOnSchedule: 1, oneTo14: 0, fifteenTo29: 0, thirtyTo59: 0, sixtyPlus: 0, missing: 0 },
  expectedDelayDistribution: { earlyOrOnSchedule: 0, oneTo14: 0, fifteenTo29: 0, thirtyTo59: 0, sixtyPlus: 0, missing: 1 },
  otpTrend: [],
  topOriginsForArrivals: [
    { icaoCode: "EGLL", iataCode: "LHR", name: "London Heathrow Airport", city: "London", country: "United Kingdom", flightCount: 1 },
  ],
  topDestinationsForDepartures: [],
  exceptions: [],
};

describe("LiveFlightBoard", () => {
  beforeEach(() => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: string | URL) => {
        const url = input.toString();
        if (url.startsWith("/v1/dashboard/flight-ops")) {
          return new Response(JSON.stringify(sampleDashboard), { status: 200 });
        }
        if (url === "/v1/flights") {
          return new Response(JSON.stringify([sampleFlight]), { status: 200 });
        }
        if (url.startsWith("/v1/airports/reference")) {
          return new Response(JSON.stringify({}), { status: 200 });
        }
        throw new Error(`Unexpected fetch: ${url}`);
      })
    );
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("renders the dashboard KPIs and flight table from the live dashboard endpoint", async () => {
    renderWithProviders(<LiveFlightBoard />);

    await waitFor(() => expect(screen.getByText("DXB Flight Operations")).toBeInTheDocument());
    expect(screen.getByText(/Dubai International Airport/)).toBeInTheDocument();
    expect(screen.getAllByText("100%").length).toBeGreaterThan(0);
    expect(screen.getAllByText("Not available").length).toBeGreaterThan(0);

    // UAE202 legitimately appears twice now — once in the Arrivals tile, once in the
    // main flight table below it — so this checks presence via getAllByText, not getByText.
    await waitFor(() => expect(screen.getAllByText("UAE202").length).toBeGreaterThan(0));
    expect(screen.getAllByText("Emirates").length).toBeGreaterThan(0);
  });

  it("shows the empty flight-board state when no flights match the current filters", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: string | URL) => {
        const url = input.toString();
        if (url.startsWith("/v1/dashboard/flight-ops")) {
          return new Response(JSON.stringify({ ...sampleDashboard, sourceSystemsPresent: [] }), { status: 200 });
        }
        if (url === "/v1/flights") {
          return new Response(JSON.stringify([]), { status: 200 });
        }
        throw new Error(`Unexpected fetch: ${url}`);
      })
    );

    renderWithProviders(<LiveFlightBoard />);

    await waitFor(() => expect(screen.getByText(/No flight data source is currently reporting/)).toBeInTheDocument());
  });
});
