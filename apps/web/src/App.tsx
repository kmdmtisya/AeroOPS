import { BrowserRouter, useLocation } from "react-router-dom";
import { useAuth } from "./auth";
import { setAccessToken } from "./api";
import AppShell from "./AppShell";

function LoginGate({ children }: { children: React.ReactNode }) {
  const auth = useAuth();
  const location = useLocation();

  // Set synchronously during render, not in a useEffect: React mounts/commits a
  // child's effects (including React Query's own fetch-on-mount effect) before this
  // component's effects run, so a token set via useEffect here would always miss the
  // very first fetch after login/reload — every page's initial load would 401 once,
  // with retry disabled (see main.tsx), leaving it stuck in an error state. Setting
  // the token during the render body instead guarantees it's current before any
  // child even starts rendering. Safe here because setAccessToken is just an
  // idempotent module-level assignment, not a state update or external effect.
  setAccessToken(auth.user?.access_token ?? null);

  if (auth.isLoading) {
    return <p className="p-6 text-ink">Signing in…</p>;
  }

  if (auth.error) {
    return (
      <p role="alert" className="p-6 text-critical">
        Sign-in error: {auth.error.message}
      </p>
    );
  }

  if (!auth.isAuthenticated) {
    void auth.signinRedirect({ state: { returnTo: location.pathname } });
    return <p className="p-6 text-ink">Redirecting to sign in…</p>;
  }

  return <>{children}</>;
}

export default function App() {
  return (
    <BrowserRouter>
      <LoginGate>
        <AppShell />
      </LoginGate>
    </BrowserRouter>
  );
}
