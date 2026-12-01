import { NavLink } from "react-router-dom";
import {
  AlertTriangle,
  Activity,
  BarChart3,
  ChevronLeft,
  ChevronRight,
  Grid3x3,
  LayoutDashboard,
  ListChecks,
  Map,
  Plane,
  Radar,
  Settings,
  Sparkles,
  Wrench,
} from "lucide-react";
import type { ReactNode } from "react";

interface NavItem {
  to: string;
  label: string;
  icon: ReactNode;
  visible: boolean;
}

export function Sidebar({
  collapsed,
  onToggle,
  roles,
  mobileOpen,
  onCloseMobile,
}: {
  collapsed: boolean;
  onToggle: () => void;
  roles: string[];
  /** On narrow viewports the sidebar renders as an off-canvas overlay instead of a
   * permanent flex column (there's no room for both sidebar and content) — this
   * controls whether that overlay is shown. Ignored at sm: and above. */
  mobileOpen: boolean;
  onCloseMobile: () => void;
}) {
  const isAdmin = roles.includes("tenant-admin");

  const items: NavItem[] = [
    { to: "/overview", label: "Operations Overview", icon: <LayoutDashboard size={18} />, visible: true },
    { to: "/live", label: "Live Flight Board", icon: <Activity size={18} />, visible: true },
    { to: "/radar", label: "Live Aircraft Radar", icon: <Radar size={18} />, visible: true },
    { to: "/flights", label: "Flights", icon: <Plane size={18} />, visible: true },
    { to: "/stands", label: "Gates & Stands", icon: <Grid3x3 size={18} />, visible: true },
    { to: "/turnarounds", label: "Aircraft Turnaround", icon: <ListChecks size={18} />, visible: true },
    { to: "/incidents", label: "Incidents & Exceptions", icon: <AlertTriangle size={18} />, visible: true },
    { to: "/analytics", label: "Analytics & Reports", icon: <BarChart3 size={18} />, visible: true },
    { to: "/resources", label: "Aircraft Resource Board", icon: <Wrench size={18} />, visible: true },
    { to: "/resources/terminal-dashboard", label: "Terminal Resource Dashboard", icon: <BarChart3 size={18} />, visible: true },
    { to: "/copilot", label: "AI Operations Copilot", icon: <Sparkles size={18} />, visible: true },
    { to: "/admin", label: "Administration", icon: <Settings size={18} />, visible: isAdmin },
    { to: "/admin/work-areas", label: "Work Area Configuration", icon: <Settings size={18} />, visible: isAdmin },
    { to: "/roadmap", label: "Roadmap", icon: <Map size={18} />, visible: true },
  ];

  const visibleItems = items.filter((item) => item.visible);

  const content = (isCollapsedOnThisViewport: boolean) => (
    <>
      <div className="flex h-14 items-center justify-between border-b border-border px-3">
        {!isCollapsedOnThisViewport && (
          <div className="flex items-center gap-2 overflow-hidden">
            <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-accent text-white">
              <Plane size={16} />
            </div>
            <span className="truncate font-semibold text-ink">AeroOps</span>
          </div>
        )}
        {isCollapsedOnThisViewport && (
          <div className="mx-auto flex h-8 w-8 items-center justify-center rounded-lg bg-accent text-white">
            <Plane size={16} />
          </div>
        )}
      </div>

      <nav className="flex-1 overflow-y-auto py-2 scroll-thin" aria-label="Main navigation">
        {visibleItems.map((item) => (
          <NavLink
            key={item.to}
            to={item.to}
            onClick={onCloseMobile}
            className={({ isActive }) =>
              `mx-2 mb-1 flex items-center gap-3 rounded-lg px-3 py-2 text-sm transition-colors motion-reduce:transition-none ${
                isActive
                  ? "bg-accent-soft font-medium text-accent-strong"
                  : "text-ink-muted hover:bg-surface-sunken hover:text-ink"
              }`
            }
            title={isCollapsedOnThisViewport ? item.label : undefined}
          >
            {item.icon}
            {!isCollapsedOnThisViewport && <span className="truncate">{item.label}</span>}
          </NavLink>
        ))}
      </nav>

      <button
        onClick={onToggle}
        className="hidden items-center justify-center gap-2 border-t border-border px-3 py-3 text-sm text-ink-faint hover:bg-surface-sunken hover:text-ink sm:flex"
        aria-label={collapsed ? "Expand sidebar" : "Collapse sidebar"}
      >
        {collapsed ? <ChevronRight size={16} /> : <ChevronLeft size={16} />}
        {!collapsed && <span>Collapse</span>}
      </button>
    </>
  );

  return (
    <>
      {/* Desktop/tablet: permanent column, width toggles between collapsed/expanded. */}
      <aside
        className={`hidden flex-col border-r border-border bg-surface-raised transition-[width] duration-150 motion-reduce:transition-none sm:flex ${
          collapsed ? "w-16" : "w-64"
        }`}
      >
        {content(collapsed)}
      </aside>

      {/* Mobile: off-canvas overlay drawer — there's no room for a permanent sidebar
          beside page content below the sm breakpoint. */}
      {mobileOpen && (
        <div className="fixed inset-0 z-40 sm:hidden" role="dialog" aria-modal="true">
          <div className="absolute inset-0 bg-black/40" onClick={onCloseMobile} />
          <aside className="absolute inset-y-0 left-0 flex w-64 flex-col border-r border-border bg-surface-raised">
            {content(false)}
          </aside>
        </div>
      )}
    </>
  );
}
