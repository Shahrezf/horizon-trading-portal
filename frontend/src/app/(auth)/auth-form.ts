import { useEffect } from "react";
import { useRouter } from "next/navigation";
import { api, ApiError, type CurrentUser } from "@/lib/api/client";

export type FormErrors = {
  fields: Record<string, string>;
  form?: string;
};

export const NO_ERRORS: FormErrors = { fields: {} };

/**
 * Maps a failed auth call onto the form. Field messages come from the backend's
 * validation (TC001), so the rules and wording live in one place.
 */
export function formErrorsFrom(e: unknown): FormErrors {
  if (!(e instanceof ApiError)) {
    return { fields: {}, form: "Something went wrong. Please try again." };
  }
  if (e.code === "EMAIL_TAKEN") {
    return { fields: { email: e.message } };
  }
  if (e.fieldErrors && Object.keys(e.fieldErrors).length > 0) {
    return { fields: e.fieldErrors };
  }
  return { fields: {}, form: e.message };
}

/** Sends an already signed-in user straight on instead of showing the form. */
export function useRedirectIfSignedIn(next: string) {
  const router = useRouter();

  useEffect(() => {
    let cancelled = false;
    api
      .get<CurrentUser>("/auth/me")
      .then(() => {
        if (!cancelled) router.replace(next);
      })
      .catch(() => {
        // Not signed in: stay on the form
      });
    return () => {
      cancelled = true;
    };
  }, [next, router]);
}
