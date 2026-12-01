import { useState } from "react";
import { Navigate, Route, Routes } from "react-router-dom";
import { useQuery } from "@tanstack/react-query";
import { fetchAirport } from "./api";
import { rolesFromAccessToken, useAuth } from "./auth";
import { TimeDisplayProvider } from "./timeDisplay";
import { Sidebar } from "./components/Sidebar";
import { Header } from "./components/Header";
import { DemoBanner } from "./components/DemoBanner";
import Overview from "./pages/Overview";
import LiveFlightBoard from "./pages/LiveFlightBoard";
import LiveRadar from "./pages/LiveRadar";
import FlightBoard from "./pages/FlightBoard";
import FlightDetail from "./pages/FlightDetail";
import StandsWorkspace from "./pages/StandsWorkspace";
import TurnaroundBoard from "./pages/TurnaroundBoard";
import IncidentList from "./pages/IncidentList";
import Analytics from "./pages/Analytics";
import Copilot from "./pages/Copilot";
import Administration from "./pages/Administration";
import WorkAreaAdministration from "./pages/WorkAreaAdministration";
import AircraftResourceBoard from "./pages/AircraftResourceBoard";
import VisitResourceDetail from "./pages/VisitResourceDetail";
import TerminalResourceDashboard from "./pages/TerminalResourceDashboard";
import Roadmap from "./pages/Roadmap";

const SIDEBAR_STORAGE_KEY = "aeroops-sidebar-collapsed";

function readStoredCollapsed(): boolean {
  try {
    return localStorage.getItem(SIDEBAR_STORAGE_KEY) === "true";
  } catch {
    return false;
  }
}

export default function AppShell() {
  const auth = useAuth();
  const roles = rolesFromAccessToken(auth.user?.access_token);
  const [collapsed, setCollapsed] = useState(readStoredCollapsed);
  const [mobileNavOpen, setMobileNavOpen] = useState(false);

  const airportQuery = useQuery({ queryKey: ["airport"], queryFn: fetchAirport });

  const toggleCollapsed = () => {
    setCollapsed((prev) => {
      const next = !prev;
      try {
        localStorage.setItem(SIDEBAR_STORAGE_KEY, String(next));
      } catch {
        // best-effort persistence only
      }
      return next;
    });
  };

  // One header button serves both layouts: on mobile there's no permanent sidebar to
  // collapse, so it opens the overlay drawer instead (see Sidebar's mobileOpen prop).
  const handleToggleSidebar = () => {
    if (window.matchMedia("(min-width: 640px)").matches) {
      toggleCollapsed();
    } else {
      setMobileNavOpen((open) => !open);
    }
  };

  const airportLabel = airportQuery.data
    ? `${airportQuery.data.name}${airportQuery.data.iataCode ? ` (${airportQuery.data.iataCode})` : ""}`
    : "AeroOps";

  return (
    <TimeDisplayProvider airportTimeZone={airportQuery.data?.timezone ?? null}>
      <div className="flex h-screen flex-col">
        <DemoBanner />
        <div className="flex min-h-0 flex-1">
          <Sidebar
            collapsed={collapsed}
            onToggle={toggleCollapsed}
            roles={roles}
            mobileOpen={mobileNavOpen}
            onCloseMobile={() => setMobileNavOpen(false)}
          />
          <div className="flex min-w-0 flex-1 flex-col">
            <Header onToggleSidebar={handleToggleSidebar} airportLabel={airportLabel} />
            <main className="min-h-0 flex-1 overflow-y-auto bg-surface p-4 scroll-thin sm:p-6">
              <Routes>
                <Route path="/" element={<Navigate to="/overview" replace />} />
                <Route path="/overview" element={<Overview />} />
                <Route path="/live" element={<LiveFlightBoard />} />
                <Route path="/radar" element={<LiveRadar />} />
                <Route path="/flights" element={<FlightBoard />} />
                <Route path="/flights/:id" element={<FlightDetail />} />
                <Route path="/stands" element={<StandsWorkspace />} />
                <Route path="/stands/board" element={<Navigate to="/stands" replace />} />
                <Route path="/turnarounds" element={<TurnaroundBoard />} />
                <Route path="/incidents" element={<IncidentList />} />
                <Route path="/analytics" element={<Analytics />} />
                <Route path="/copilot" element={<Copilot />} />
                <Route path="/admin" element={<Administration />} />
                <Route path="/admin/work-areas" element={<WorkAreaAdministration />} />
                <Route path="/resources" element={<AircraftResourceBoard />} />
                <Route path="/resources/visits/:flightLegId" element={<VisitResourceDetail />} />
                <Route path="/resources/terminal-dashboard" element={<TerminalResourceDashboard />} />
                <Route path="/roadmap" element={<Roadmap />} />
              </Routes>
            </main>
          </div>
        </div>
      </div>
    </TimeDisplayProvider>
  );
}
