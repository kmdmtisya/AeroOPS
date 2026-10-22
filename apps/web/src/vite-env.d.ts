/// <reference types="vite/client" />

interface ImportMetaEnv {
  readonly VITE_OIDC_AUTHORITY_BASE?: string;
  readonly VITE_OIDC_ISSUER?: string;
  readonly VITE_DEMO_MODE?: string;
  readonly VITE_FEATURE_COPILOT?: string;
  /** TEMPORARY dev-only Keycloak login bypass — see auth.tsx's buildDevBypassAuthValue
   * and docs/AEROOPS_EXECUTION_PLAN_PHASE6.md Step 6.6. Must be re-disabled once real
   * login is confirmed working again; never set true outside local dev. */
  readonly VITE_DEV_AUTH_BYPASS?: string;
  readonly VITE_DEV_AUTH_BYPASS_ROLE?: string;
  readonly VITE_DEV_AUTH_BYPASS_USERNAME?: string;
}

interface ImportMeta {
  readonly env: ImportMetaEnv;
}
