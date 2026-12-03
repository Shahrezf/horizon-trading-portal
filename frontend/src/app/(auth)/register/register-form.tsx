"use client";

import { useState, type FormEvent } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { toast } from "sonner";
import { api, type CurrentUser } from "@/lib/api/client";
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
import {
  formErrorsFrom,
  NO_ERRORS,
  useRedirectIfSignedIn,
  type FormErrors,
} from "../auth-form";

export function RegisterForm({ next }: { next: string }) {
  const router = useRouter();
  const [errors, setErrors] = useState<FormErrors>(NO_ERRORS);
  const [pending, setPending] = useState(false);
  useRedirectIfSignedIn(next);

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    setPending(true);
    setErrors(NO_ERRORS);
    try {
      // Register also signs the user in (cookies are set on the response)
      const user = await api.post<CurrentUser>("/auth/register", {
        displayName: String(form.get("displayName") ?? ""),
        email: String(form.get("email") ?? ""),
        password: String(form.get("password") ?? ""),
      });
      toast.success(`Welcome to Horizon, ${user.displayName}.`);
      // Signed in, but the app stays locked until the emailed link is opened
      router.replace(user.emailVerified ? next : "/verify-email/sent");
    } catch (e) {
      setErrors(formErrorsFrom(e));
      setPending(false);
    }
  }

  return (
    <Card>
      <CardHeader>
        <CardTitle className="text-xl">Create account</CardTitle>
        <CardDescription>
          Practice trading crypto with simulated money.
        </CardDescription>
      </CardHeader>
      <CardContent>
        <form id="register-form" onSubmit={onSubmit} noValidate>
          <FieldGroup>
            {errors.form && (
              <p role="alert" className="text-sm text-destructive">
                {errors.form}
              </p>
            )}
            <Field data-invalid={!!errors.fields.displayName}>
              <FieldLabel htmlFor="displayName">Display name</FieldLabel>
              <Input
                id="displayName"
                name="displayName"
                autoComplete="nickname"
                aria-invalid={!!errors.fields.displayName}
              />
              <FieldError>{errors.fields.displayName}</FieldError>
            </Field>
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
            <Field data-invalid={!!errors.fields.password}>
              <FieldLabel htmlFor="password">Password</FieldLabel>
              <Input
                id="password"
                name="password"
                type="password"
                autoComplete="new-password"
                aria-invalid={!!errors.fields.password}
                aria-describedby="password-hint"
              />
              {errors.fields.password ? (
                <FieldError>{errors.fields.password}</FieldError>
              ) : (
                <FieldDescription id="password-hint">
                  At least 8 characters.
                </FieldDescription>
              )}
            </Field>
          </FieldGroup>
        </form>
      </CardContent>
      <CardFooter className="flex-col gap-3">
        <Button
          type="submit"
          form="register-form"
          className="w-full"
          disabled={pending}
        >
          {pending ? "Creating account..." : "Create account"}
        </Button>
        <p className="mt-1 text-sm text-muted-foreground">
          Already have an account?
        </p>
        <Button asChild variant="outline" className="w-full">
          <Link href="/login">Log in</Link>
        </Button>
      </CardFooter>
    </Card>
  );
}
