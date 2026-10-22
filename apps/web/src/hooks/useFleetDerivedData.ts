import { useMemo } from "react";
import { useQuery } from "@tanstack/react-query";
import { fetchRiskBatch, fetchTurnaroundBatch } from "../api";
import type { FlightView, RiskView, TurnaroundView } from "../types";

/**
 * Fetches risk data for a set of flights via the batch endpoint — one HTTP call for the
 * whole set rather than one per flight. Replaces the earlier per-flight useQueries
 * fan-out, which issued N requests per page load (flagged in
 * docs/AEROOPS_EXECUTION_PLAN_PHASE6.md Step 6.7's "Known consequence" note as the
 * concrete trigger this was eventually worth fixing).
 */
export function useFleetRisks(flights: FlightView[]): {
  risks: RiskView[];
  risksByFlightId: Record<string, RiskView>;
  isLoading: boolean;
} {
  const flightIds = useMemo(() => flights.map((f) => f.id).sort(), [flights]);
  const { data, isLoading } = useQuery({
    queryKey: ["risk", "batch", flightIds],
    queryFn: () => fetchRiskBatch(flightIds),
    enabled: flightIds.length > 0,
  });
  const risksByFlightId = data ?? {};
  return {
    risks: Object.values(risksByFlightId),
    risksByFlightId,
    isLoading,
  };
}

export function useFleetTurnarounds(flights: FlightView[]): {
  turnarounds: TurnaroundView[];
  turnaroundsByFlightId: Record<string, TurnaroundView>;
  isLoading: boolean;
} {
  const flightIds = useMemo(() => flights.map((f) => f.id).sort(), [flights]);
  const { data, isLoading } = useQuery({
    queryKey: ["turnaround", "batch", flightIds],
    queryFn: () => fetchTurnaroundBatch(flightIds),
    enabled: flightIds.length > 0,
  });
  const turnaroundsByFlightId = data ?? {};
  return {
    turnarounds: Object.values(turnaroundsByFlightId),
    turnaroundsByFlightId,
    isLoading,
  };
}
