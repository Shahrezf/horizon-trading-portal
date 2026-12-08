"use client";

import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useState,
} from "react";
import { useRouter } from "next/navigation";
import { Loader2Icon } from "lucide-react";
import { toast } from "sonner";
import { api, ApiError, type CurrentUser } from "@/lib/api/client";
import { Button } from "@/components/ui/button";

type SessionState =
  | { status: "loading" }
  | { status: "authenticated"; user: CurrentUser }
  | { status: "unauthenticated" }
  | { status: "error"; message: string };

type SessionContextValue = SessionState & {
  reload: () => void;
  logout: () => Promise<void>;
  /** Swap in the user a call returned (e.g. after a rename), without reloading. */
  updateUser: (user: CurrentUser) => void;
};

const SessionContext = createContext<SessionContextValue | null>(null);

/**
 * Loads the signed-in user from GET /auth/me. The frontend never sees a token, so
 * this is the only source of session state (FR-01).
 */
export function SessionProvider({ children }: { children: React.ReactNode }) {
  const [state, setState] = useState<SessionState>({ status: "loading" });
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let cancelled = false;
    api
      .get<CurrentUser>("/auth/me")
      .then((user) => {
        if (!cancelled) setState({ status: "authenticated", user });
      })
      .catch((e: unknown) => {
        if (cancelled) return;
        // On 401 the API client has already tried a refresh and is redirecting
        setState(
          e instanceof ApiError && e.status === 401
            ? { status: "unauthenticated" }
            : {
                status: "error",
                message:
                  e instanceof Error
                    ? e.message
                    : "Could not load your session.",
              },
        );
      });
    return () => {
      cancelled = true;
    };
  }, [attempt]);

  const reload = useCallback(() => {
    setState({ status: "loading" });
    setAttempt((n) => n + 1);
  }, []);

  const updateUser = useCallback((user: CurrentUser) => {
    setState({ status: "authenticated", user });
  }, []);

  /** Revokes the refresh session server-side and clears both cookies (TC006). */
  const logout = useCallback(async () => {
    try {
      await api.post<void>("/auth/logout");
      window.location.replace("/login");
    } catch (e) {
      toast.error(
        e instanceof ApiError ? e.message : "Could not log out. Try again.",
      );
    }
  }, []);

  return (
    <SessionContext.Provider value={{ ...state, reload, logout, updateUser }}>
      {children}
    </SessionContext.Provider>
  );
}

export function useSession(): SessionContextValue {
  const value = useContext(SessionContext);
  if (!value) throw new Error("useSession must be used inside SessionProvider");
  return value;
}

/** The signed-in user. Only for components rendered inside {@link SessionGate}. */
export function useCurrentUser(): CurrentUser {
  const session = useSession();
  if (session.status !== "authenticated") {
    throw new Error("useCurrentUser must be used inside SessionGate");
  }
  return session.user;
}

/**
 * Renders children only for a signed-in user (TC003) whose email is verified
 * (FR-01). Unverified users are sent to "check your email". Inside the app, users
 * who have not linked a bank and funded their wallet are sent to /onboarding
 * (FR-02, FR-03); the onboarding pages pass `requireOnboarded={false}`.
 */
export function SessionGate({
  children,
  requireOnboarded = true,
}: {
  children: React.ReactNode;
  requireOnboarded?: boolean;
}) {
  const session = useSession();
  const router = useRouter();
  const user = session.status === "authenticated" ? session.user : undefined;
  const unverified = user !== undefined && !user.emailVerified;
  const notOnboarded =
    requireOnboarded && user !== undefined && !user.onboarding.complete;

  useEffect(() => {
    if (unverified) router.replace("/verify-email/sent");
    else if (notOnboarded) router.replace("/onboarding");
  }, [unverified, notOnboarded, router]);

  if (user && !unverified && !notOnboarded) return children;

  if (session.status === "error") {
    return (
      <div
        role="alert"
        className="flex min-h-screen flex-col items-center justify-center gap-4 px-4 text-center"
      >
        <p className="text-muted-foreground">{session.message}</p>
        <Button variant="outline" onClick={session.reload}>
          Try again
        </Button>
      </div>
    );
  }

  // Loading, or redirecting to /login, /verify-email/sent or /onboarding
  return (
    <div
      className="flex min-h-screen items-center justify-center"
      aria-live="polite"
    >
      <Loader2Icon aria-hidden className="size-6 animate-spin" />
      <span className="sr-only">Checking your session...</span>
    </div>
  );
}
