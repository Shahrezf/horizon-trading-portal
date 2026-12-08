"use client";

import { useState, type FormEvent } from "react";
import Link from "next/link";
import { MailCheckIcon } from "lucide-react";
import { api } from "@/lib/api/client";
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
  FieldError,
  FieldGroup,
  FieldLabel,
} from "@/components/ui/field";
import { Input } from "@/components/ui/input";
import { formErrorsFrom, NO_ERRORS, type FormErrors } from "../auth-form";

/**
 * "Forgot password?" (F4). The backend answers the same way whether or not the
 * email has an account, so this page always says "if an account exists".
 */
export function ForgotPasswordForm() {
  const [errors, setErrors] = useState<FormErrors>(NO_ERRORS);
  const [pending, setPending] = useState(false);
  const [sentTo, setSentTo] = useState<string>();

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const email = String(new FormData(event.currentTarget).get("email") ?? "");
    setPending(true);
    setErrors(NO_ERRORS);
    try {
      await api.post<void>("/auth/password/forgot", { email });
      setSentTo(email.trim());
    } catch (e) {
      setErrors(formErrorsFrom(e));
    } finally {
      setPending(false);
    }
  }

  if (sentTo) {
    return (
      <Card>
        <CardHeader>
          <span className="mb-2 flex size-10 items-center justify-center rounded-lg bg-primary/10 text-primary">
            <MailCheckIcon aria-hidden className="size-5" />
          </span>
          <CardTitle className="text-xl">Check your email</CardTitle>
          <CardDescription role="status">
            If an account exists for{" "}
            <span className="font-medium text-foreground">{sentTo}</span>, we
            sent it a link to choose a new password. The link works once and
            expires in 1 hour.
          </CardDescription>
        </CardHeader>
        <CardContent className="text-sm text-muted-foreground">
          Nothing arrived? Check your spam folder, or try again in a minute.
        </CardContent>
        <CardFooter className="flex-col gap-3">
          <Button asChild className="w-full">
            <Link href="/login">Back to log in</Link>
          </Button>
          <Button
            variant="ghost"
            className="w-full"
            onClick={() => setSentTo(undefined)}
          >
            Use a different email
          </Button>
        </CardFooter>
      </Card>
    );
  }

  return (
    <Card>
      <CardHeader>
        <CardTitle className="text-xl">Forgot your password?</CardTitle>
        <CardDescription>
          Enter your account email and we&apos;ll send you a link to choose a
          new one.
        </CardDescription>
      </CardHeader>
      <CardContent>
        <form id="forgot-form" onSubmit={onSubmit} noValidate>
          <FieldGroup>
            {errors.form && (
              <p role="alert" className="text-sm text-destructive">
                {errors.form}
              </p>
            )}
            <Field data-invalid={!!errors.fields.email}>
              <FieldLabel htmlFor="email">Email</FieldLabel>
              <Input
                id="email"
                name="email"
                type="email"
                autoComplete="email"
                aria-invalid={!!errors.fields.email}
              />
              <FieldError>{errors.fields.email}</FieldError>
            </Field>
          </FieldGroup>
        </form>
      </CardContent>
      <CardFooter className="flex-col gap-3">
        <Button
          type="submit"
          form="forgot-form"
          className="w-full"
          disabled={pending}
        >
          {pending ? "Sending..." : "Send reset link"}
        </Button>
        <Button asChild variant="ghost" className="w-full">
          <Link href="/login">Back to log in</Link>
        </Button>
      </CardFooter>
    </Card>
  );
}
