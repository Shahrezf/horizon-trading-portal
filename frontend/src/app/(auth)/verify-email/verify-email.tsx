"use client";

import { useEffect, useRef, useState } from "react";
import Link from "next/link";
import { CircleAlertIcon, CircleCheckIcon, Loader2Icon } from "lucide-react";
import { api, ApiError } from "@/lib/api/client";
import { Button } from "@/components/ui/button";
import {
  Card,
  CardDescription,
  CardFooter,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";

type State =
  | { status: "verifying" }
  | { status: "verified" }
  | { status: "failed"; message: string };

/**
 * Opened from the emailed link (FR-01). The token is sent with a POST, so a mail
 * scanner that only fetches the page cannot spend it. Works signed in or not.
 */
export function VerifyEmail({ token }: { token: string }) {
  const [state, setState] = useState<State>(() =>
    token
      ? { status: "verifying" }
      : { status: "failed", message: "This link is missing its token." },
  );
  const sent = useRef(false);

  useEffect(() => {
    if (!token || sent.current) return;
    sent.current = true; // once, even when React runs effects twice in dev
    // Drop the token from the address bar and history
    window.history.replaceState(null, "", "/verify-email");
    api
      .post<void>("/auth/verify-email", { token })
      .then(() => setState({ status: "verified" }))
      .catch((e: unknown) =>
        setState({
          status: "failed",
          message:
            e instanceof ApiError
              ? e.message
              : "Could not verify your email. Please try again.",
        }),
      );
  }, [token]);

  if (state.status === "verifying") {
    return (
      <Card>
        <CardHeader className="items-center" aria-live="polite">
          <Loader2Icon aria-hidden className="size-6 animate-spin" />
          <CardTitle className="text-xl">Verifying your email...</CardTitle>
        </CardHeader>
      </Card>
    );
  }

  if (state.status === "verified") {
    return (
      <Card>
        <CardHeader>
          <span className="mb-2 flex size-10 items-center justify-center rounded-lg bg-emerald-500/10 text-emerald-600">
            <CircleCheckIcon aria-hidden className="size-5" />
          </span>
          <CardTitle className="text-xl">Email verified</CardTitle>
          <CardDescription>
            Thanks for confirming. Your Horizon account is ready.
          </CardDescription>
        </CardHeader>
        <CardFooter>
          <Button asChild className="w-full">
            <Link href="/dashboard">Continue to Horizon</Link>
          </Button>
        </CardFooter>
      </Card>
    );
  }

  return (
    <Card>
      <CardHeader>
        <span className="mb-2 flex size-10 items-center justify-center rounded-lg bg-destructive/10 text-destructive">
          <CircleAlertIcon aria-hidden className="size-5" />
        </span>
        <CardTitle className="text-xl">
          We could not verify your email
        </CardTitle>
        <CardDescription role="alert">{state.message}</CardDescription>
      </CardHeader>
      <CardFooter className="flex-col gap-3">
        <Button asChild className="w-full">
          <Link href="/verify-email/sent">Send a new link</Link>
        </Button>
        <Button asChild variant="outline" className="w-full">
          <Link href="/login">Log in</Link>
        </Button>
      </CardFooter>
    </Card>
  );
}
