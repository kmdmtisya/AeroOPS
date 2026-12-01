import { fireEvent, screen, waitFor } from "@testing-library/react";
import { vi, describe, it, expect, beforeEach, afterEach } from "vitest";
import { TerminalWorkAreaTile } from "./TerminalWorkAreaTile";
import { renderWithProviders } from "../../test-utils";
import type { TerminalResourceSummaryView, WorkAreaInstanceView } from "../../types";

const workAreas: WorkAreaInstanceView[] = [
  {
    id: "wa-1",
    masterId: "master-1",
    sourceCode: "RAMP",
    displayLabel: "Ramp",
    scope: "TERMINAL",
    terminal: "T1",
    organization: null,
    serviceMode: null,
    active: true,
    effectiveFrom: "2026-11-01T00:00:00Z",
    effectiveTo: null,
    capabilities: [],
  },
];

const summary: TerminalResourceSummaryView = {
  terminal: "T1",
  date: "2026-11-18",
  asOf: "2026-11-18T10:00:00Z",
  byWorkArea: [
    { workAreaInstanceId: "wa-1", roleOrType: "RAMP_AGENT", required: 4, assigned: 1, actual: 0, coveragePercent: 25, shortfall: 3 },
  ],
  hourlySeries: [],
  atRiskVisits: [],
  namedEquipmentUnitsByType: {},
  visitsByWorkArea: {
    "wa-1": [
      { workAreaInstanceId: "wa-1", visitId: "visit-1", flightLegId: "flight-1", roleOrType: "RAMP_AGENT", required: 4, assigned: 1, actual: 0, shortfall: 3 },
    ],
  },
};

describe("TerminalWorkAreaTile", () => {
  beforeEach(() => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: string | URL) => {
        const url = input.toString();
        if (url.startsWith("/v1/terminals/T1/resource-summary")) {
          return new Response(JSON.stringify(summary), { status: 200 });
        }
        throw new Error(`Unexpected fetch: ${url}`);
      }),
    );
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("shows the terminal name, shortfall badge, and work-area dropdown options", async () => {
    renderWithProviders(
      <TerminalWorkAreaTile terminal="T1" date="2026-11-18" workAreas={workAreas} flightsById={new Map()} />,
    );

    expect(screen.getByText("T1")).toBeInTheDocument();
    await waitFor(() => expect(screen.getByText("Shortfall 3")).toBeInTheDocument());
    expect(screen.getByText(/Ramp \(shortfall 3\)/)).toBeInTheDocument();
  });

  it("drills down to the specific aircraft when a work area is selected", async () => {
    renderWithProviders(
      <TerminalWorkAreaTile terminal="T1" date="2026-11-18" workAreas={workAreas} flightsById={new Map()} />,
    );
    await waitFor(() => expect(screen.getByText("Shortfall 3")).toBeInTheDocument());

    const select = screen.getByLabelText("Work area");
    fireEvent.change(select, { target: { value: "wa-1" } });

    const link = await screen.findByRole("link", { name: /flight-1/ });
    expect(link).toHaveAttribute("href", "/resources/visits/flight-1");
    expect(screen.getByText(/RAMP_AGENT: 1\/4 assigned/)).toBeInTheDocument();
    expect(screen.getByText("(short 3)")).toBeInTheDocument();
  });
});
