import { useState } from "react";

const IATA_CODE_PATTERN = /^[A-Za-z0-9]{2}$/;

/** The public logo CDN this component uses is keyed by 2-letter IATA code, but most of
 * this app's live data (OpenSky's callsign-derived `carrier`) is a 3-letter ICAO code
 * instead (see OpenSkyFlightMapper's CALLSIGN_PATTERN) — airlineIata is only ever
 * populated by a provider that actually reports it (FlightAware). This is a small,
 * manually-curated ICAO->IATA table for the airlines observed in this project's real DXB
 * OpenSky traffic, same "bundle a small static reference table" convention
 * airport-reference.json already uses. Only confident, well-known mappings are listed —
 * an unmapped code falls back to the initials badge honestly rather than guessing. */
const ICAO_TO_IATA: Record<string, string> = {
  UAE: "EK", // Emirates
  FDB: "FZ", // flydubai
  IGO: "6E", // IndiGo
  AIC: "AI", // Air India
  QTR: "QR", // Qatar Airways
  GFA: "GF", // Gulf Air
  THY: "TK", // Turkish Airlines
  RJA: "RJ", // Royal Jordanian
  AXB: "IX", // Air India Express
  PGT: "PC", // Pegasus Airlines
  MSR: "MS", // EgyptAir
  OMA: "WY", // Oman Air
  KQA: "KQ", // Kenya Airways
  CYP: "CY", // Cyprus Airways
  BBC: "BG", // Biman Bangladesh Airlines
  SVA: "SV", // Saudia
  IAW: "IA", // Iraqi Airways
  ETH: "ET", // Ethiopian Airlines
  CEB: "5J", // Cebu Pacific
  ALK: "UL", // SriLankan Airlines
};

/** Real airline logo, loaded live from a free public logo CDN (Kiwi.com's, keyed by IATA
 * code — no API key, no formal licensing relationship, same best-effort usage most
 * open-source flight trackers rely on). Falls back to the original text-fallback "logo"
 * (initials in a colored circle) whenever there's no usable IATA code or the image fails
 * to load (unknown airline, CDN miss, offline) — never a broken image, never fabricated. */
export function AirlineBadge({
  carrier,
  airlineName,
  airlineIata,
}: {
  carrier: string;
  airlineName: string | null;
  airlineIata?: string | null;
}) {
  const [imageFailed, setImageFailed] = useState(false);
  const code =
    (airlineIata && IATA_CODE_PATTERN.test(airlineIata)
      ? airlineIata
      : IATA_CODE_PATTERN.test(carrier)
        ? carrier
        : (ICAO_TO_IATA[carrier.toUpperCase()] ?? null)
    )?.toUpperCase() ?? null;
  const initials = carrier.slice(0, 2).toUpperCase();
  const hue = hashHue(carrier);

  return (
    <span className="inline-flex items-center gap-2">
      {code && !imageFailed ? (
        <img
          key={code}
          src={`https://images.kiwi.com/airlines/64/${code}.png`}
          alt=""
          className="h-6 w-6 shrink-0 rounded-full bg-white object-contain"
          loading="lazy"
          onError={() => setImageFailed(true)}
        />
      ) : (
        <span
          className="flex h-6 w-6 shrink-0 items-center justify-center rounded-full text-[10px] font-semibold text-white"
          style={{ backgroundColor: `hsl(${hue}, 55%, 42%)` }}
          aria-hidden
        >
          {initials}
        </span>
      )}
      <span className="truncate">{airlineName ?? carrier}</span>
    </span>
  );
}

function hashHue(code: string): number {
  let hash = 0;
  for (let i = 0; i < code.length; i++) hash = (hash * 31 + code.charCodeAt(i)) % 360;
  return hash;
}
