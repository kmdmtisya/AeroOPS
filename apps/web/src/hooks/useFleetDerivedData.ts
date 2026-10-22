import { useQueries } from "@tanstack/react-query";
import { fetchFlightRisk, fetchTurnaroundForFlight } from "../api";
import type { FlightView, RiskView, TurnaroundView } from "../types";

/**
 * Fetches risk/turnaround data for every given flight via the existing single-flight
 * endpoints — reasonable at this system's current scale (a handful of synthetic
 * flights), not a batch call. See the portal plan's note on this: a future batch
 * endpoint would be needed before this scales to hundreds of visible flights.
 */
export function useFleetRisks(flights: FlightView[]): { risks: RiskView[]; isLoading: boolean } {
  const results = useQueries({
    queries: flights.map((f) => ({
      queryKey: ["flight", f.id, "risk"],
      queryFn: () => fetchFlightRisk(f.id),
    })),
  });
  return {
    risks: results.map((r) => r.data).filter((d): d is RiskView => !!d),
    isLoading: results.some((r) => r.isLoading),
  };
}

export function useFleetTurnarounds(flights: FlightView[]): { turnarounds: TurnaroundView[]; isLoading: boolean } {
  const results = useQueries({
    queries: flights.map((f) => ({
      queryKey: ["turnaround", f.id],
      queryFn: () => fetchTurnaroundForFlight(f.id),
    })),
  });
  return {
    turnarounds: results.map((r) => r.data).filter((d): d is TurnaroundView => !!d),
    isLoading: results.some((r) => r.isLoading),
  };
}
