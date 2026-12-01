import type { ReactNode } from "react";
import {
  AuthContext,
  AuthProvider as OidcAuthProvider,
  useAuth as useOidcAuth,
  type AuthContextProps,
} from "react-oidc-context";

// Keycloak's KC_HOSTNAME (see infra/docker-compose.yml) pins every token's "iss" claim to
// http://keycloak:8081/realms/aeroops regardless of which host:port a caller actually used to
// reach Keycloak — the same reason the API validates JWTs against that exact issuer string.
// A browser can also reach Keycloak directly via "keycloak:8081" (matching this ISSUER
// exactly) once "keycloak" resolves to 127.0.0.1 — e.g. via a hosts-file entry — which is
// required for Keycloak's own rendered pages (e.g. the login form) to work, since those
// pages' links are generated from KC_HOSTNAME too, not from whatever host:port the browser
// used to get there. Rather than depend on that being set up, we point AUTHORITY_BASE at
// localhost:8081 (always reachable, no hosts-file entry required) and skip oidc-client-ts's
// discovery fetch (which would otherwise resolve to AUTHORITY_BASE's issuer field and diverge
// from the "iss" claim the API actually validates against) by supplying explicit endpoint
// metadata: real, browser-reachable URLs for every endpoint, but the exact issuer string that
// will actually appear in the token's "iss" claim.
const AUTHORITY_BASE = import.meta.env.VITE_OIDC_AUTHORITY_BASE ?? "http://localhost:8081/realms/aeroops";
const ISSUER = import.meta.env.VITE_OIDC_ISSUER ?? "http://keycloak:8081/realms/aeroops";

const oidcConfig = {
  authority: AUTHORITY_BASE,
  client_id: "aeroops-web",
  redirect_uri: window.location.origin,
  post_logout_redirect_uri: window.location.origin,
  response_type: "code",
  scope: "openid profile email",
  metadata: {
    issuer: ISSUER,
    authorization_endpoint: `${AUTHORITY_BASE}/protocol/openid-connect/auth`,
    token_endpoint: `${AUTHORITY_BASE}/protocol/openid-connect/token`,
    end_session_endpoint: `${AUTHORITY_BASE}/protocol/openid-connect/logout`,
    jwks_uri: `${AUTHORITY_BASE}/protocol/openid-connect/certs`,
    userinfo_endpoint: `${AUTHORITY_BASE}/protocol/openid-connect/userinfo`,
  },
  onSigninCallback: () => {
    window.history.replaceState({}, document.title, window.location.pathname);
  },
};

/**
 * TEMPORARY, DEV-ONLY: when VITE_DEV_AUTH_BYPASS=true, skip the real Keycloak OIDC
 * redirect entirely and present an already-authenticated fake session — for exercising
 * the portal before/without the "keycloak" hosts-file entry being set up. Mirrors the
 * backend's own aeroops.dev-auth-bypass flag (see SecurityConfig/DevAuthBypassFilter);
 * the two are configured independently, so turning one on does NOT turn the other on —
 * both must be enabled together for API calls to actually succeed under this bypass.
 * Tracked in docs/AEROOPS_EXECUTION_PLAN_PHASE6.md Step 6.6 to be removed/disabled once
 * real login is confirmed working again.
 */
const DEV_AUTH_BYPASS_ENABLED = import.meta.env.VITE_DEV_AUTH_BYPASS === "true";

function buildDevBypassAuthValue(): AuthContextProps {
  const role = import.meta.env.VITE_DEV_AUTH_BYPASS_ROLE ?? "controller";
  const username = import.meta.env.VITE_DEV_AUTH_BYPASS_USERNAME ?? "demo.controller";
  // Same unsigned-JWT-shaped token test-utils.tsx already builds for fakeAuthContextValue
  // — rolesFromAccessToken only ever base64-decodes the middle segment, no signature check.
  const payload = { realm_access: { roles: [role] } };
  const fakeAccessToken = `x.${btoa(JSON.stringify(payload))}.x`;

  return {
    isLoading: false,
    isAuthenticated: true,
    activeNavigator: undefined,
    error: undefined,
    settings: oidcConfig,
    user: {
      access_token: fakeAccessToken,
      profile: { preferred_username: username, sub: username },
    } as AuthContextProps["user"],
    signinRedirect: async () => undefined,
    signinPopup: async () => undefined as never,
    signinSilent: async () => null,
    signinResourceOwnerCredentials: async () => undefined as never,
    signoutRedirect: async () => undefined,
    signoutPopup: async () => undefined,
    signoutSilent: async () => undefined,
    querySessionStatus: async () => null,
    revokeTokens: async () => undefined,
    startSilentRenew: () => undefined,
    stopSilentRenew: () => undefined,
    removeUser: async () => undefined,
    clearStaleState: async () => undefined,
  } as unknown as AuthContextProps;
}

export function AuthProvider({ children }: { children: ReactNode }) {
  if (DEV_AUTH_BYPASS_ENABLED) {
    return <AuthContext.Provider value={buildDevBypassAuthValue()}>{children}</AuthContext.Provider>;
  }
  return <OidcAuthProvider {...oidcConfig}>{children}</OidcAuthProvider>;
}

export const useAuth = useOidcAuth;

/** Decodes the realm_access.roles claim out of a Keycloak access token (no signature check —
 * the API is the actual authority; the frontend only uses this to decide what UI to show). */
export function rolesFromAccessToken(accessToken: string | undefined): string[] {
  if (!accessToken) return [];
  const parts = accessToken.split(".");
  if (parts.length !== 3) return [];
  try {
    const payload = JSON.parse(atob(parts[1].replace(/-/g, "+").replace(/_/g, "/")));
    return payload.realm_access?.roles ?? [];
  } catch {
    return [];
  }
}

const MUTATING_ROLES = ["controller", "planner", "tenant-admin"];

export function canMutateIncidentsAndStands(roles: string[]): boolean {
  return roles.some((role) => MUTATING_ROLES.includes(role));
}

export function canCompleteTasks(roles: string[]): boolean {
  return canMutateIncidentsAndStands(roles) || roles.includes("handler");
}

/** Audit history is sensitive provenance data — restrict to roles with an operational
 * or oversight reason to see it, mirroring the backend's own mutating-role set plus
 * the dedicated auditor role. The API itself does not restrict this endpoint (no GET
 * in this codebase carries @PreAuthorize), so this is a frontend-only visibility
 * choice, not a security boundary the backend also enforces. */
export function canViewAudit(roles: string[]): boolean {
  return canMutateIncidentsAndStands(roles) || roles.includes("auditor");
}

export function canAdmin(roles: string[]): boolean {
  return roles.includes("tenant-admin");
}

/** Propose/approve/cancel an allocation or configure work areas — same role set as
 * canMutateIncidentsAndStands, named separately so call sites in the resourcing pages read
 * on their own terms (see docs/AEROOPS_EXECUTION_PLAN_PHASE10.md). */
export function canManageAllocations(roles: string[]): boolean {
  return canMutateIncidentsAndStands(roles);
}

/** Accept/start/pause/resume/complete/record-actual/no-show on an allocation — widened to
 * include handler, matching the backend's own per-action role gating for execution-type
 * allocation transitions. */
export function canOperateAllocations(roles: string[]): boolean {
  return canCompleteTasks(roles);
}
