"use client";

import { useEffect, useState, type FormEvent } from "react";
import Link from "next/link";
import { CircleAlertIcon, CircleCheckIcon } from "lucide-react";
import { api, ApiError } from "@/lib/api/client";
import { Button } from "@/components/ui/button";
import {
  Card,
  CardContent,
  CardDescription,
  CardFooter,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import {
  Field,
  FieldDescription,
  FieldError,
  FieldGroup,
  FieldLabel,
} from "@/components/ui/field";
import { Input } from "@/components/ui/input";
import { formErrorsFrom, NO_ERRORS, type FormErrors } from "../auth-form";

type State =
  | { status: "form" }
  | { status: "done" }
  | { status: "bad-link"; message: string };

/**
 * Opened from the emailed reset link (F4). The token goes in a POST with the new
 * password, so a mail scanner that only fetches the page cannot spend it.
 */
export function ResetPasswordForm({ token }: { token: string }) {
  const [state, setState] = useState<State>(() =>
    token
      ? { status: "form" }
      : { status: "bad-link", message: "This link is missing its token." },
  );
  const [errors, setErrors] = useState<FormErrors>(NO_ERRORS);
  const [pending, setPending] = useState(false);

  // Drop the token from the address bar and history; it stays in memory for the POST
  useEffect(() => {
    if (token) window.history.replaceState(null, "", "/reset-password");
  }, [token]);

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const newPassword = String(form.get("newPassword") ?? "");
    const confirm = String(form.get("confirmPassword") ?? "");
    if (newPassword !== confirm) {
      setErrors({ fields: { confirmPassword: "The passwords don't match." } });
      return;
    }
    setPending(true);
    setErrors(NO_ERRORS);
    try {
      await api.post<void>("/auth/password/reset", { token, newPassword });
      setState({ status: "done" });
    } catch (e) {
      if (
        e instanceof ApiError &&
        (e.code === "RESET_TOKEN_INVALID" || e.code === "RESET_TOKEN_EXPIRED")
      ) {
        setState({ status: "bad-link", message: e.message });
      } else {
        setErrors(formErrorsFrom(e));
      }
      setPending(false);
    }
  }

  if (state.status === "done") {
    return (
      <Card>
        <CardHeader>
          <span className="mb-2 flex size-10 items-center justify-center rounded-lg bg-emerald-500/10 text-emerald-600">
            <CircleCheckIcon aria-hidden className="size-5" />
          </span>
          <CardTitle className="text-xl">Password changed</CardTitle>
          <CardDescription role="status">
            You&apos;ve been signed out on every device. Log in with your new
            password.
          </CardDescription>
        </CardHeader>
        <CardFooter>
          <Button asChild className="w-full">
            <Link href="/login">Log in</Link>
          </Button>
        </CardFooter>
      </Card>
    );
  }

  if (state.status === "bad-link") {
    return (
      <Card>
        <CardHeader>
          <span className="mb-2 flex size-10 items-center justify-center rounded-lg bg-destructive/10 text-destructive">
            <CircleAlertIcon aria-hidden className="size-5" />
          </span>
          <CardTitle className="text-xl">This link doesn&apos;t work</CardTitle>
          <CardDescription role="alert">{state.message}</CardDescription>
        </CardHeader>
        <CardFooter className="flex-col gap-3">
          <Button asChild className="w-full">
            <Link href="/forgot-password">Send a new link</Link>
          </Button>
          <Button asChild variant="outline" className="w-full">
            <Link href="/login">Log in</Link>
          </Button>
        </CardFooter>
      </Card>
    );
  }

  return (
    <Card>
      <CardHeader>
        <CardTitle className="text-xl">Choose a new password</CardTitle>
        <CardDescription>
          This signs you out on every device. You&apos;ll log in again after.
        </CardDescription>
      </CardHeader>
      <CardContent>
        <form id="reset-form" onSubmit={onSubmit} noValidate>
          <FieldGroup>
            {errors.form && (
              <p role="alert" className="text-sm text-destructive">
                {errors.form}
              </p>
            )}
            <Field data-invalid={!!errors.fields.newPassword}>
              <FieldLabel htmlFor="newPassword">New password</FieldLabel>
              <Input
                id="newPassword"
                name="newPassword"
                type="password"
                autoComplete="new-password"
                aria-invalid={!!errors.fields.newPassword}
                aria-describedby="new-password-hint"
              />
              <FieldDescription id="new-password-hint">
                8 to 128 characters.
              </FieldDescription>
              <FieldError>{errors.fields.newPassword}</FieldError>
            </Field>
            <Field data-invalid={!!errors.fields.confirmPassword}>
              <FieldLabel htmlFor="confirmPassword">
                Confirm new password
              </FieldLabel>
              <Input
                id="confirmPassword"
                name="confirmPassword"
                type="password"
                autoComplete="new-password"
                aria-invalid={!!errors.fields.confirmPassword}
              />
              <FieldError>{errors.fields.confirmPassword}</FieldError>
            </Field>
          </FieldGroup>
        </form>
      </CardContent>
      <CardFooter>
        <Button
          type="submit"
          form="reset-form"
          className="w-full"
          disabled={pending}
        >
          {pending ? "Saving..." : "Set new password"}
        </Button>
      </CardFooter>
    </Card>
  );
}
