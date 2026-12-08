"use client";

import { useState, type FormEvent } from "react";
import Link from "next/link";
import { CompassIcon, LandmarkIcon, LogOutIcon } from "lucide-react";
import { toast } from "sonner";
import { PageHeader } from "@/components/page-header";
import { useCurrentUser, useSession } from "@/components/session-provider";
import { ThemeSwitcher } from "@/components/theme";
import { Badge } from "@/components/ui/badge";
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
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import {
  Field,
  FieldDescription,
  FieldError,
  FieldGroup,
  FieldLabel,
} from "@/components/ui/field";
import { Input } from "@/components/ui/input";
import { Skeleton } from "@/components/ui/skeleton";
import { ToggleGroup, ToggleGroupItem } from "@/components/ui/toggle-group";
import {
  api,
  ApiError,
  type CurrentUser,
  type LinkedAccount,
} from "@/lib/api/client";
import { useApi } from "@/lib/api/use-api";
import type { FxRate } from "@/lib/api/market";
import type { DisplayCurrency } from "@/lib/currency";
import { RESTART_TOUR_URL } from "@/lib/tour";
import { formatMoney, formatQuantity } from "@/lib/format";

type Errors = { fields: Record<string, string>; form?: string };
const NO_ERRORS: Errors = { fields: {} };

function errorsFrom(e: unknown): Errors {
  if (!(e instanceof ApiError)) {
    return { fields: {}, form: "Something went wrong. Please try again." };
  }
  if (e.fieldErrors && Object.keys(e.fieldErrors).length > 0) {
    return { fields: e.fieldErrors };
  }
  return { fields: {}, form: e.message };
}

/** The settings page (F5). Every change goes through the backend; nothing is stored here. */
export function SettingsView() {
  return (
    <div className="flex flex-col gap-6">
      <PageHeader
        title="Settings"
        description="Your profile, appearance, currency, the guided tour, password and signed-in devices."
      />
      <div className="grid max-w-3xl gap-4">
        <ProfileCard />
        <AppearanceCard />
        <CurrencyCard />
        <TourCard />
        <PasswordCard />
        <BankCard />
        <SessionsCard />
      </div>
    </div>
  );
}

/** Light, Dark or System (G8). Saved in this browser only. */
function AppearanceCard() {
  return (
    <Card>
      <CardHeader>
        <CardTitle>Appearance</CardTitle>
        <CardDescription>
          Choose a theme. System follows your device&apos;s setting. Saved in
          this browser.
        </CardDescription>
      </CardHeader>
      <CardContent>
        <ThemeSwitcher />
      </CardContent>
    </Card>
  );
}

/** Restart the first-sign-in tour (G10). It runs on the dashboard. */
function TourCard() {
  return (
    <Card>
      <CardHeader>
        <CardTitle>Guided tour</CardTitle>
        <CardDescription>
          A short walk through the dashboard, markets, portfolio and settings.
        </CardDescription>
      </CardHeader>
      <CardContent>
        <Button asChild variant="outline">
          <Link href={RESTART_TOUR_URL}>
            <CompassIcon data-icon="inline-start" />
            Restart the tour
          </Link>
        </Button>
      </CardContent>
    </Card>
  );
}

const CURRENCIES: { value: DisplayCurrency; label: string }[] = [
  { value: "USD", label: "US dollar (USD)" },
  { value: "CAD", label: "Canadian dollar (CAD)" },
];

/**
 * USD or CAD (G9). Saved to the account, so it follows the user to every device. With CAD,
 * every amount is shown in CAD and amounts are typed in CAD; money is still held in USD.
 */
function CurrencyCard() {
  const user = useCurrentUser();
  const { updateUser } = useSession();
  const [pending, setPending] = useState(false);
  const fx = useApi<FxRate>("/market/fx");

  async function choose(currency: DisplayCurrency) {
    if (currency === user.displayCurrency || pending) return;
    setPending(true);
    try {
      updateUser(
        await api.patch<CurrentUser>("/auth/me", { displayCurrency: currency }),
      );
      toast.success(`Amounts are now shown in ${currency}.`);
    } catch (e) {
      toast.error(errorsFrom(e).form ?? "Could not save. Please try again.");
      setPending(false);
    }
  }

  return (
    <Card>
      <CardHeader>
        <CardTitle>Currency</CardTitle>
        <CardDescription>
          Show amounts and type them in US or Canadian dollars. Your practice
          money is always held in USD; CAD amounts are converted at the live
          rate. Saved to your account.
        </CardDescription>
      </CardHeader>
      <CardContent className="flex flex-col gap-3">
        <ToggleGroup
          type="single"
          value={user.displayCurrency}
          disabled={pending}
          onValueChange={(v) => {
            if (v) void choose(v as DisplayCurrency);
          }}
          aria-label="Display currency"
          className="w-fit rounded-lg bg-muted p-0.5"
        >
          {CURRENCIES.map(({ value, label }) => (
            <ToggleGroupItem
              key={value}
              value={value}
              className="rounded-md px-3 text-sm font-medium text-muted-foreground data-[state=on]:bg-card data-[state=on]:text-foreground data-[state=on]:shadow-sm"
            >
              {label}
            </ToggleGroupItem>
          ))}
        </ToggleGroup>
        <p className="figure text-sm text-muted-foreground" aria-live="polite">
          {fx.data
            ? `1 USD = ${formatQuantity(fx.data.rate)} CAD`
            : fx.loading
              ? "Loading the exchange rate..."
              : "The exchange rate is unavailable right now."}
        </p>
      </CardContent>
    </Card>
  );
}

function ProfileCard() {
  const user = useCurrentUser();
  const { updateUser } = useSession();
  const [name, setName] = useState(user.displayName);
  const [errors, setErrors] = useState<Errors>(NO_ERRORS);
  const [pending, setPending] = useState(false);
  const unchanged = name.trim() === user.displayName;

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setPending(true);
    setErrors(NO_ERRORS);
    try {
      const updated = await api.patch<CurrentUser>("/auth/me", {
        displayName: name,
      });
      updateUser(updated);
      setName(updated.displayName);
      toast.success("Name saved.");
    } catch (e) {
      setErrors(errorsFrom(e));
    } finally {
      setPending(false);
    }
  }

  return (
    <Card>
      <CardHeader>
        <CardTitle>Profile</CardTitle>
        <CardDescription>How Horizon greets you.</CardDescription>
      </CardHeader>
      <CardContent>
        <form id="profile-form" onSubmit={onSubmit} noValidate>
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
                maxLength={50}
                value={name}
                onChange={(e) => setName(e.target.value)}
                aria-invalid={!!errors.fields.displayName}
              />
              <FieldError>{errors.fields.displayName}</FieldError>
            </Field>
            <Field>
              <FieldLabel htmlFor="email">Email</FieldLabel>
              <Input
                id="email"
                value={user.email}
                readOnly
                disabled
                aria-describedby="email-hint"
              />
              <FieldDescription id="email-hint">
                Your email can&apos;t be changed.
              </FieldDescription>
            </Field>
          </FieldGroup>
        </form>
      </CardContent>
      <CardFooter className="justify-end">
        <Button
          type="submit"
          form="profile-form"
          disabled={pending || unchanged}
        >
          {pending ? "Saving..." : "Save name"}
        </Button>
      </CardFooter>
    </Card>
  );
}

function PasswordCard() {
  const [errors, setErrors] = useState<Errors>(NO_ERRORS);
  const [pending, setPending] = useState(false);

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    const currentPassword = String(form.get("currentPassword") ?? "");
    const newPassword = String(form.get("newPassword") ?? "");
    if (newPassword !== String(form.get("confirmPassword") ?? "")) {
      setErrors({ fields: { confirmPassword: "The passwords don't match." } });
      return;
    }
    setPending(true);
    setErrors(NO_ERRORS);
    try {
      await api.post<void>("/auth/password", { currentPassword, newPassword });
      formElement.reset();
      toast.success(
        "Password changed. Your other devices have been signed out.",
      );
    } catch (e) {
      setErrors(errorsFrom(e));
    } finally {
      setPending(false);
    }
  }

  return (
    <Card>
      <CardHeader>
        <CardTitle>Password</CardTitle>
        <CardDescription>
          Changing it signs you out on your other devices. You stay signed in
          here.
        </CardDescription>
      </CardHeader>
      <CardContent>
        <form id="password-form" onSubmit={onSubmit} noValidate>
          <FieldGroup>
            {errors.form && (
              <p role="alert" className="text-sm text-destructive">
                {errors.form}
              </p>
            )}
            <Field data-invalid={!!errors.fields.currentPassword}>
              <FieldLabel htmlFor="currentPassword">
                Current password
              </FieldLabel>
              <Input
                id="currentPassword"
                name="currentPassword"
                type="password"
                autoComplete="current-password"
                aria-invalid={!!errors.fields.currentPassword}
              />
              <FieldError>{errors.fields.currentPassword}</FieldError>
            </Field>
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
      <CardFooter className="justify-end">
        <Button type="submit" form="password-form" disabled={pending}>
          {pending ? "Saving..." : "Change password"}
        </Button>
      </CardFooter>
    </Card>
  );
}

/** Read-only view of the linked sandbox bank (FR-02). */
function BankCard() {
  const accounts = useApi<LinkedAccount[]>("/bank/accounts");
  const account = accounts.data?.[0];

  return (
    <Card>
      <CardHeader>
        <CardTitle>Linked bank</CardTitle>
        <CardDescription>
          The sandbox bank that funds your practice wallet.
        </CardDescription>
      </CardHeader>
      <CardContent>
        {accounts.loading ? (
          <Skeleton className="h-12" />
        ) : account ? (
          <div className="flex flex-wrap items-center gap-3">
            <span className="flex size-10 items-center justify-center rounded-lg bg-muted">
              <LandmarkIcon aria-hidden className="size-5" />
            </span>
            <div className="min-w-0 flex-1">
              <p className="font-medium">
                {account.institutionName} ••{account.mask}
              </p>
              <p className="text-sm text-muted-foreground">
                {account.accountName} · Bank balance{" "}
                <span className="figure">
                  {formatMoney(account.bankBalance)}
                </span>
              </p>
            </div>
            <Badge
              variant={account.status === "ACTIVE" ? "secondary" : "outline"}
            >
              {account.status === "ACTIVE"
                ? "Active"
                : account.status === "PENDING"
                  ? "Pending"
                  : "Failed"}
            </Badge>
          </div>
        ) : accounts.error ? (
          <p role="alert" className="text-sm text-destructive">
            {accounts.error.message}
          </p>
        ) : (
          <p className="text-sm text-muted-foreground">No bank linked yet.</p>
        )}
      </CardContent>
    </Card>
  );
}

function SessionsCard() {
  const [confirming, setConfirming] = useState(false);
  const [pending, setPending] = useState(false);

  async function signOutEverywhere() {
    setPending(true);
    try {
      await api.post<void>("/auth/logout-all");
      window.location.replace("/login");
    } catch (e) {
      setPending(false);
      toast.error(
        e instanceof ApiError ? e.message : "Could not sign out. Try again.",
      );
    }
  }

  return (
    <Card>
      <CardHeader>
        <CardTitle>Signed-in devices</CardTitle>
        <CardDescription>
          Lost a device, or signed in somewhere you shouldn&apos;t have? Sign
          out everywhere, this browser included.
        </CardDescription>
      </CardHeader>
      <CardFooter className="justify-end">
        <Button variant="outline" onClick={() => setConfirming(true)}>
          <LogOutIcon data-icon="inline-start" />
          Sign out of all devices
        </Button>
      </CardFooter>

      <Dialog
        open={confirming}
        onOpenChange={(open) => !pending && setConfirming(open)}
      >
        <DialogContent showCloseButton={!pending}>
          <DialogHeader>
            <DialogTitle>Sign out of all devices?</DialogTitle>
            <DialogDescription>
              Every device signed in to your account will be signed out within
              15 minutes, and this browser right away. You can log in again with
              your password.
            </DialogDescription>
          </DialogHeader>
          <DialogFooter>
            <Button
              variant="outline"
              onClick={() => setConfirming(false)}
              disabled={pending}
            >
              Cancel
            </Button>
            <Button
              variant="destructive"
              onClick={signOutEverywhere}
              disabled={pending}
            >
              {pending ? "Signing out..." : "Sign out everywhere"}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </Card>
  );
}
