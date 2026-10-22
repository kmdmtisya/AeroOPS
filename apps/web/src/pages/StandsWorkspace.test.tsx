import { screen, waitFor } from "@testing-library/react";
import { vi, describe, it, expect, beforeEach, afterEach } from "vitest";
import StandsWorkspace from "./StandsWorkspace";
import { renderWithProviders } from "../test-utils";
import type { StandAssignmentView, StandView } from "../types";

const sampleStand: StandView = { id: "s1", code: "A12", terminal: "T1" };

const sampleAssignment: StandAssignmentView = {
  id: "a1",
  flightLegId: "f1",
  standId: "s1",
  windowStart: "2026-09-30T10:00:00Z",
  windowEnd: "2026-09-30T11:00:00Z",
  status: "ACTIVE",
  override: false,
};

describe("StandsWorkspace", () => {
  beforeEach(() => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: string | URL) => {
        const url = input.toString();
        if (url === "/v1/stands") {
          return new Response(JSON.stringify([sampleStand]), { status: 200 });
        }
        if (url.startsWith("/v1/stands/board")) {
          return new Response(JSON.stringify([sampleAssignment]), { status: 200 });
        }
        throw new Error(`Unexpected fetch: ${url}`);
      })
    );
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("renders stands from GET /v1/stands and occupancy from GET /v1/stands/board", async () => {
    renderWithProviders(<StandsWorkspace />);

    await waitFor(() => expect(screen.getAllByText("A12").length).toBeGreaterThan(0));
    expect(fetch).toHaveBeenCalledWith("/v1/stands", expect.anything());
    expect(fetch).toHaveBeenCalledWith(expect.stringContaining("/v1/stands/board?date="), expect.anything());
  });
});
