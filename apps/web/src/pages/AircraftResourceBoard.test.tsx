import { fireEvent, screen, waitFor } from "@testing-library/react";
import { vi, describe, it, expect, beforeEach, afterEach } from "vitest";
import AircraftResourceBoard from "./AircraftResourceBoard";
import { renderWithProviders } from "../test-utils";
import type { FlightView } from "../types";

// The page defaults its date filter to "today" (see AircraftResourceBoard.tsx's todayIso()),
// so fixtures use the real current date rather than a fixed one — otherwise these tests
// would only pass on the one day a hardcoded date happened to match.
const TODAY = new Date().toISOString().slice(0, 10);

function flight(overrides: Partial<FlightView>): FlightView {
  return {
    id: "f1",
    carrier: "SA",
    flightNumber: "100",
    serviceDate: TODAY,
    origin: "CPT",
    destination: "JNB",
    scheduledOnBlock: `${TODAY}T10:00:00Z`,
    estimatedOnBlock: null,
    actualOnBlock: null,
    scheduledOffBlock: "2026-11-18T11:00:00Z",
    estimatedOffBlock: null,
    actualOffBlock: null,
    lifecycle: "SCHEDULED",
    sourceSystem: "SIMULATED_AOCC",
    updatedAt: "2026-11-18T09:00:00Z",
    airlineName: null,
    airlineIata: null,
    airlineIcao: null,
    callsign: null,
    codeshares: [],
    aircraftRegistration: null,
    aircraftType: null,
    originTerminal: "T1",
    destinationTerminal: null,
    originGate: null,
    destinationGate: null,
    scheduledTakeoff: null,
    estimatedTakeoff: null,
    actualTakeoff: null,
    scheduledLanding: null,
    estimatedLanding: null,
    actualLanding: null,
    providerStatus: null,
    cancelled: false,
    diverted: false,
    ...overrides,
  };
}

const flights: FlightView[] = [
  flight({ id: "f1", carrier: "SA", flightNumber: "100", aircraftRegistration: "ZS-ABC" }),
  flight({ id: "f2", carrier: "EK", flightNumber: "202", aircraftRegistration: "A6-XYZ", originTerminal: "T3" }),
];

describe("AircraftResourceBoard", () => {
  beforeEach(() => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: string | URL) => {
        const url = input.toString();
        if (url === "/v1/flights") {
          return new Response(JSON.stringify(flights), { status: 200 });
        }
        throw new Error(`Unexpected fetch: ${url}`);
      }),
    );
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("renders every flight from GET /v1/flights", async () => {
    renderWithProviders(<AircraftResourceBoard />);

    await waitFor(() => expect(screen.getByText("SA100")).toBeInTheDocument());
    expect(screen.getByText("EK202")).toBeInTheDocument();
  });

  it("filters by the search query against registration", async () => {
    renderWithProviders(<AircraftResourceBoard />);
    await waitFor(() => expect(screen.getByText("SA100")).toBeInTheDocument());

    const searchBox = screen.getByPlaceholderText("Flight, registration, route…");
    fireEvent.change(searchBox, { target: { value: "A6-XYZ" } });

    await waitFor(() => expect(screen.queryByText("SA100")).not.toBeInTheDocument());
    expect(screen.getByText("EK202")).toBeInTheDocument();
  });

  it("shows an empty state when no flight matches the filters", async () => {
    renderWithProviders(<AircraftResourceBoard />);
    await waitFor(() => expect(screen.getByText("SA100")).toBeInTheDocument());

    const searchBox = screen.getByPlaceholderText("Flight, registration, route…");
    fireEvent.change(searchBox, { target: { value: "NOTHING-MATCHES" } });

    await waitFor(() => expect(screen.getByText(/No flights match these filters/)).toBeInTheDocument());
  });
});
