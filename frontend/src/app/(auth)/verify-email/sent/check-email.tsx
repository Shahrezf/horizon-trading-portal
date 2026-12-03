"use client";

import { useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { Loader2Icon, MailIcon } from "lucide-react";
import { toast } from "sonner";
import { api, ApiError } from "@/lib/api/client";
import { useSession } from "@/components/session-provider";
import { Button } from "@/components/ui/button";
import {
  Card,
  CardContent,
  CardDescription,
  CardFooter,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";

/** Matches the backend's resend cooldown (app.auth.email-verification). */
const COOLDOWN_SECONDS = 60;

/**
 * Shown after sign-up and whenever an unverified user opens the app (FR-01).
 * The user stays signed in; the emailed link finishes verification.
 */
export function CheckEmail() {
  const session = useSession();
  const router = useRouter();
  const [sending, setSending] = useState(false);
  const [wait, setWait] = useState(0);

  const verified =
    session.status === "authenticated" && session.user.emailVerified;

  useEffect(() => {
    if (verified) router.replace("/dashboard");
  }, [verified, router]);

  useEffect(() => {
    if (wait <= 0) return;
    const timer = setTimeout(() => setWait((s) => s - 1), 1000);
    return () => clearTimeout(timer);
  }, [wait]);

  if (session.status === "error") {
    return (
      <Card>
        <CardContent role="alert" className="flex flex-col gap-4">
          <p className="text-sm text-muted-foreground">{session.message}</p>
          <Button variant="outline" onClick={session.reload}>
            Try again
          </Button>
        </CardContent>
      </Card>
    );
  }

  if (session.status !== "authenticated" || verified) {
    // Loading, redirecting to /login, or verified and moving on
    return (
      <div className="flex justify-center py-12" aria-live="polite">
        <Loader2Icon aria-hidden className="size-6 animate-spin" />
        <span className="sr-only">Loading...</span>
      </div>
    );
  }

  async function resend() {
    setSending(true);
    try {
      await api.post<void>("/auth/verify-email/resend");
      toast.success("We sent you a new link.");
      setWait(COOLDOWN_SECONDS);
    } catch (e) {
      if (e instanceof ApiError && e.code === "EMAIL_ALREADY_VERIFIED") {
        session.reload();
        return;
      }
      toast.error(
        e instanceof ApiError ? e.message : "Could not send the email.",
      );
      if (e instanceof ApiError && e.code === "RATE_LIMITED") {
        setWait(COOLDOWN_SECONDS);
      }
    } finally {
      setSending(false);
    }
  }

  return (
    <Card>
      <CardHeader>
        <span className="mb-2 flex size-10 items-center justify-center rounded-lg bg-primary/10 text-primary">
          <MailIcon aria-hidden className="size-5" />
        </span>
        <CardTitle className="text-xl">Check your email</CardTitle>
        <CardDescription>
          We sent a confirmation link to{" "}
          <span className="font-medium text-foreground">
            {session.user.email}
          </span>
          . Open it to finish setting up your account.
        </CardDescription>
      </CardHeader>
      <CardContent className="text-sm text-muted-foreground">
        The link expires in 24 hours. If you cannot find the email, check your
        spam folder or send a new one.
      </CardContent>
      <CardFooter className="flex-col gap-3">
        <Button
          className="w-full"
          onClick={resend}
          disabled={sending || wait > 0}
        >
          {sending
            ? "Sending..."
            : wait > 0
              ? `Send a new link (${wait}s)`
              : "Send a new link"}
        </Button>
        <Button variant="outline" className="w-full" onClick={session.reload}>
          I have verified my email
        </Button>
        <Button
          variant="link"
          className="text-muted-foreground"
          onClick={session.logout}
        >
          Use a different account
        </Button>
      </CardFooter>
    </Card>
  );
}
