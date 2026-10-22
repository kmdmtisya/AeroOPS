import { CartesianGrid, Legend, Line, LineChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import type { FlightOpsOtpTrendPoint } from "../../types";
import { NoDataNote } from "../QueryState";

/** Arrival/departure OTP trend over the selected range — this project's first Recharts
 * LineChart. Points with a null onTimePercent (zero denominator) render as a gap, not a
 * fabricated zero, by simply passing `null` through to Recharts (which breaks the line at
 * that point rather than drawing through it). */
export function PunctualityTrendChart({ points }: { points: FlightOpsOtpTrendPoint[] }) {
  const hasAnyData = points.some((p) => p.arrivalOtp.onTimePercent != null || p.departureOtp.onTimePercent != null);
  if (!hasAnyData) {
    return <NoDataNote reason="not enough flights with recorded actual times yet in this range" />;
  }

  const data = points.map((p) => ({
    label: p.label,
    arrival: p.arrivalOtp.onTimePercent,
    arrivalEligible: p.arrivalOtp.eligibleCount,
    arrivalProvisional: p.arrivalOtp.provisional,
    departure: p.departureOtp.onTimePercent,
    departureEligible: p.departureOtp.eligibleCount,
    departureProvisional: p.departureOtp.provisional,
  }));

  return (
    <ResponsiveContainer width="100%" height={240}>
      <LineChart data={data} aria-label="Arrival and departure on-time performance trend">
        <CartesianGrid strokeDasharray="3 3" className="stroke-border" />
        <XAxis dataKey="label" tick={{ fontSize: 11 }} />
        <YAxis tick={{ fontSize: 11 }} domain={[0, 100]} unit="%" />
        <Tooltip
          formatter={(value, name, entry) => {
            if (value == null || typeof value !== "number") return ["Not available", name];
            const payload = entry.payload as (typeof data)[number];
            const eligible = name === "Arrival OTP" ? payload.arrivalEligible : payload.departureEligible;
            const provisional = name === "Arrival OTP" ? payload.arrivalProvisional : payload.departureProvisional;
            return [`${value.toFixed(0)}% (n=${eligible})${provisional ? " — provisional" : ""}`, name];
          }}
        />
        <Legend wrapperStyle={{ fontSize: 12 }} />
        <Line
          type="monotone"
          dataKey="arrival"
          name="Arrival OTP"
          stroke="var(--color-accent)"
          strokeWidth={2}
          dot={{ r: 3 }}
          connectNulls={false}
        />
        <Line
          type="monotone"
          dataKey="departure"
          name="Departure OTP"
          stroke="var(--color-success)"
          strokeWidth={2}
          dot={{ r: 3 }}
          connectNulls={false}
        />
      </LineChart>
    </ResponsiveContainer>
  );
}
