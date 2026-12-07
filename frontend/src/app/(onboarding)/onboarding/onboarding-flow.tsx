"use client";

import { useEffect, useState, type FormEvent } from "react";
import { useRouter } from "next/navigation";
import {
  ArrowRightIcon,
  BuildingIcon,
  CheckIcon,
  Loader2Icon,
} from "lucide-react";
import { useCurrentUser } from "@/components/session-provider";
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
  FieldLabel,
} from "@/components/ui/field";
import { Input } from "@/components/ui/input";
import { Skeleton } from "@/components/ui/skeleton";
import {
  api,
  ApiError,
  type Deposit,
  type LinkedAccount,
} from "@/lib/api/client";
import { useApi } from "@/lib/api/use-api";
import { formatMoney } from "@/lib/format";
import { cn } from "@/lib/utils";
import {
  clearPendingDeposit,
  loadPendingDeposit,
  savePendingDeposit,
} from "./pending-deposit";

const STEPS = ["Link bank", "Fund wallet", "Done"] as const;
type Step = 0 | 1 | 2;

/** Alpaca opens the account within seconds; the backend also checks every 60 s. */
const LINK_POLL_MS = 5_000;
/** Well past a normal link: offer a retry, which resumes from the last step. */
const LINK_SLOW_MS = 5 * 60_000;

/** Offered when the bank holds at least that much, plus "all of it". */
const QUICK_AMOUNTS = [1000, 2500, 5000];
const MAX_DEPOSIT = 1_000_000;
const AMOUNT_PATTERN = /^\d+(\.\d{1,2})?$/;

function errorMessage(e: unknown, fallback: string) {
  return e instanceof ApiError ? e.message : fallback;
}

/**
 * Three-step onboarding (Figures 7 to 9): link the sandbox bank (FR-02), fund the
 * practice wallet (FR-03), then the "all set" screen. Both providers are sandboxes
 * and settle slowly, so each step shows a waiting state instead of blocking.
 */
export function OnboardingFlow() {
  const user = useCurrentUser();
  const router = useRouter();
  // Decided once from the session on arrival; finishing the flow here must still
  // show the Done step instead of jumping straight to the dashboard.
  const [alreadyDone] = useState(user.onboarding.complete);
  const [linked, setLinked] = useState<LinkedAccount>();
  const [deposit, setDeposit] = useState<Deposit>();

  const accounts = useApi<LinkedAccount[]>(
    alreadyDone ? null : "/bank/accounts",
  );
  // The list is the newest view once it has a row; the POST response fills the gap
  const account = accounts.data?.[0] ?? linked;

  useEffect(() => {
    if (alreadyDone) router.replace("/dashboard");
  }, [alreadyDone, router]);

  if (alreadyDone) return null;

  const step: Step =
    account?.status !== "ACTIVE" ? 0 : deposit === undefined ? 1 : 2;

  return (
    <div className="flex flex-col gap-6">
      <Stepper current={step} />
      {accounts.loading && !linked ? (
        <Card>
          <CardHeader>
            <Skeleton className="h-6 w-48" />
            <Skeleton className="h-4 w-full" />
          </CardHeader>
          <CardContent>
            <Skeleton className="h-9 w-full" />
          </CardContent>
        </Card>
      ) : step === 0 ? (
        <LinkBankStep
          account={account}
          loadError={accounts.error}
          onLinked={(next) => {
            setLinked(next);
            accounts.reload();
          }}
          onPoll={accounts.reload}
        />
      ) : step === 1 && account ? (
        <FundWalletStep account={account} onFunded={setDeposit} />
      ) : account && deposit ? (
        <DoneStep account={account} deposit={deposit} />
      ) : null}
    </div>
  );
}

function Stepper({ current }: { current: Step }) {
  return (
    <ol
      className="flex items-center justify-center gap-1"
      aria-label="Setup progress"
    >
      {STEPS.map((label, i) => {
        const done = i < current;
        const active = i === current;
        return (
          <li key={label} className="flex items-center gap-1.5">
            <span
              className={cn(
                "flex size-6 items-center justify-center rounded-full text-xs font-medium",
                done &&
                  "bg-emerald-500/15 text-emerald-700 dark:text-emerald-400",
                active && "bg-primary text-primary-foreground",
                !done && !active && "bg-muted text-muted-foreground",
              )}
              aria-hidden
            >
              {done ? <CheckIcon className="size-3.5" /> : i + 1}
            </span>
            <span
              className={cn(
                "text-sm whitespace-nowrap",
                active
                  ? "font-medium text-foreground"
                  : "text-muted-foreground",
              )}
              aria-current={active ? "step" : undefined}
            >
              {label}
              {done && <span className="sr-only"> (done)</span>}
            </span>
            {i < STEPS.length - 1 && (
              <span
                aria-hidden
                className="mx-0.5 h-px w-3 bg-border sm:mx-1 sm:w-8"
              />
            )}
          </li>
        );
      })}
    </ol>
  );
}

// ------------------------------------------------------------------ step 1

function LinkBankStep({
  account,
  loadError,
  onLinked,
  onPoll,
}: {
  account: LinkedAccount | undefined;
  loadError: ApiError | undefined;
  onLinked: (account: LinkedAccount) => void;
  onPoll: () => void;
}) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string>();
  // Set once a link has been PENDING for a long time; each attempt starts the clock again
  const [slow, setSlow] = useState(false);
  const [attempt, setAttempt] = useState(0);
  const settingUp = account?.status === "PENDING";
  const failed = account?.status === "FAILED";

  // The backend finishes a pending link in the background; check until it is ACTIVE
  useEffect(() => {
    if (!settingUp) return;
    const started = Date.now();
    const id = window.setInterval(() => {
      if (document.visibilityState === "visible") onPoll();
      if (Date.now() - started > LINK_SLOW_MS) setSlow(true);
    }, LINK_POLL_MS);
    return () => window.clearInterval(id);
  }, [settingUp, onPoll, attempt]);

  async function connect() {
    setBusy(true);
    setError(undefined);
    setSlow(false);
    setAttempt((n) => n + 1);
    try {
      // No body: the backend uses fixed sandbox test identity data (FR-02)
      onLinked(await api.post<LinkedAccount>("/bank/accounts"));
    } catch (e) {
      // A provider failure (502) is safe to retry; the backend resumes where it stopped
      setError(errorMessage(e, "Could not reach the server. Try again."));
    } finally {
      setBusy(false);
    }
  }

  const shownError =
    error ??
    (failed
      ? "Setting up your sandbox accounts failed. Try again to pick up where it stopped."
      : loadError?.message);

  return (
    <Card>
      <CardHeader>
        <CardTitle className="text-xl">Link a sandbox bank account</CardTitle>
        <CardDescription>
          Horizon opens a practice checking account at Unit&apos;s sandbox bank
          and a practice brokerage wallet at Alpaca&apos;s sandbox, then links
          the two. No real bank is contacted and none of your personal details
          are sent.
        </CardDescription>
      </CardHeader>
      <CardContent className="flex flex-col gap-4">
        {settingUp ? (
          <div
            role="status"
            className="flex gap-3 rounded-lg border bg-muted/40 p-3 text-sm"
          >
            <Loader2Icon
              aria-hidden
              className="mt-0.5 size-4 shrink-0 animate-spin"
            />
            <p>
              <span className="font-medium">Setting up your accounts.</span>{" "}
              <span className="text-muted-foreground">
                {slow
                  ? "This is taking longer than usual. Try again to pick up where it stopped."
                  : "This usually takes a few seconds. This page moves on by itself, and it keeps going if you leave."}
              </span>
            </p>
          </div>
        ) : (
          <div className="flex items-center gap-3 rounded-lg border p-3 text-sm">
            <span className="flex size-9 items-center justify-center rounded-lg bg-primary/10 text-primary">
              <BuildingIcon aria-hidden className="size-4" />
            </span>
            <span>
              <span className="block font-medium">Unit Sandbox Bank</span>
              <span className="block text-muted-foreground">
                Checking, opened with practice money
              </span>
            </span>
          </div>
        )}
        {shownError && (
          <p role="alert" className="text-sm text-destructive">
            {shownError}
          </p>
        )}
      </CardContent>
      <CardFooter>
        <Button
          className="w-full"
          onClick={connect}
          disabled={busy || (settingUp && !slow)}
        >
          {busy ? (
            <>
              <Loader2Icon data-icon="inline-start" className="animate-spin" />
              Opening accounts...
            </>
          ) : settingUp && !slow ? (
            "Waiting for approval..."
          ) : failed || error ? (
            "Try again"
          ) : (
            "Connect bank"
          )}
        </Button>
      </CardFooter>
    </Card>
  );
}

// ------------------------------------------------------------------ step 2

/** A dollar amount as the input shows it: "5000" or "1234.56" (cents rounded down). */
function toAmount(n: number): string {
  const cents = Math.floor(n * 100);
  return cents % 100 === 0 ? String(cents / 100) : (cents / 100).toFixed(2);
}

function validateAmount(raw: string): string | undefined {
  const value = raw.trim();
  if (!value) return "Enter an amount.";
  if (!AMOUNT_PATTERN.test(value)) {
    return "Use a number with at most 2 decimal places.";
  }
  const n = Number(value);
  if (n <= 0) return "Enter an amount greater than $0.00.";
  if (n > MAX_DEPOSIT) return "The most you can add at once is $1,000,000.00.";
  return undefined;
}

function FundWalletStep({
  account,
  onFunded,
}: {
  account: LinkedAccount;
  onFunded: (deposit: Deposit) => void;
}) {
  const balance = Number(account.bankBalance);
  const quickAmounts = [
    ...QUICK_AMOUNTS.filter((n) => n < balance).map(String),
    ...(balance > 0 ? [toAmount(balance)] : []),
  ];
  // An attempt whose outcome was never learned. This step only renders after the
  // linked account loads in the browser, so localStorage is available here.
  const [resumed] = useState(() =>
    typeof window === "undefined" ? undefined : loadPendingDeposit(account.id),
  );
  const [amount, setAmount] = useState(
    () => resumed?.amount ?? toAmount(Math.min(5000, Math.max(balance, 0))),
  );
  const [fieldError, setFieldError] = useState<string>();
  const [formError, setFormError] = useState(() =>
    resumed
      ? `Your last deposit of ${formatMoney(resumed.amount)} did not finish.`
      : undefined,
  );
  const [busy, setBusy] = useState(false);
  // Reused on every retry, so a retry never moves money twice (TC008). A request the
  // backend refuses stores nothing, so the key stays valid when the amount is fixed.
  const [idempotencyKey] = useState(() => resumed?.key ?? crypto.randomUUID());
  // Once an attempt may have reached the bank, retries must send the same key and
  // amount, even after a reload, so the amount is locked until it succeeds.
  const [locked, setLocked] = useState(!!resumed);

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const invalid = validateAmount(amount);
    setFieldError(invalid);
    setFormError(undefined);
    if (invalid) return;

    setBusy(true);
    const sent = { key: idempotencyKey, amount: amount.trim() };
    // Saved before sending: if the tab closes mid-request, the next visit resumes it
    savePendingDeposit(account.id, sent);
    try {
      const deposit = await api.post<Deposit>(
        "/wallet/deposits",
        { linkedAccountId: account.id, amount: sent.amount },
        { "Idempotency-Key": sent.key },
      );
      clearPendingDeposit(account.id);
      onFunded(deposit);
    } catch (e) {
      if (e instanceof ApiError && e.status < 500) {
        // Refused before any money moved (bad amount, unknown account): start clean
        clearPendingDeposit(account.id);
        setLocked(false);
        if (e.fieldErrors?.amount) setFieldError(e.fieldErrors.amount);
        else setFormError(e.message);
      } else {
        setLocked(true);
        setFormError(errorMessage(e, "Could not reach the server."));
      }
      setBusy(false);
    }
  }

  return (
    <Card>
      <CardHeader>
        <CardTitle className="text-xl">Fund your practice wallet</CardTitle>
        <CardDescription>
          Move practice money from {account.institutionName}{" "}
          {account.accountName} ••{account.mask} into your wallet. Available:{" "}
          <span className="font-medium text-foreground">
            {formatMoney(account.bankBalance)}
          </span>
        </CardDescription>
      </CardHeader>
      <CardContent>
        <form
          id="fund-form"
          onSubmit={onSubmit}
          noValidate
          className="flex flex-col gap-4"
        >
          <Field data-invalid={!!fieldError}>
            <FieldLabel htmlFor="amount">Amount (USD)</FieldLabel>
            <Input
              id="amount"
              name="amount"
              inputMode="decimal"
              autoComplete="off"
              value={amount}
              readOnly={locked}
              aria-invalid={!!fieldError}
              aria-describedby="amount-hint"
              onChange={(e) => {
                setAmount(e.target.value);
                setFieldError(undefined);
              }}
            />
            <div
              className="flex flex-wrap gap-2"
              role="group"
              aria-label="Quick amounts"
            >
              {quickAmounts.map((value) => (
                <Button
                  key={value}
                  type="button"
                  variant={amount === value ? "secondary" : "outline"}
                  size="sm"
                  disabled={locked}
                  onClick={() => {
                    setAmount(value);
                    setFieldError(undefined);
                  }}
                >
                  {Number(value) === balance && quickAmounts.length > 1
                    ? "All"
                    : formatMoney(value).replace(".00", "")}
                </Button>
              ))}
            </div>
            <FieldDescription id="amount-hint">
              Up to $1,000,000.00 and no more than your bank balance.
            </FieldDescription>
            <FieldError>{fieldError}</FieldError>
          </Field>
          {formError && (
            <p role="alert" className="text-sm text-destructive">
              {formError}
              {locked && " Try again to finish the same deposit."}
            </p>
          )}
          <p className="rounded-lg border border-amber-500/30 bg-amber-500/8 px-3 py-2 text-sm">
            Simulated deposit. No real money moves.
          </p>
        </form>
      </CardContent>
      <CardFooter>
        <Button
          type="submit"
          form="fund-form"
          className="w-full"
          disabled={busy}
        >
          {busy ? (
            <>
              <Loader2Icon data-icon="inline-start" className="animate-spin" />
              Adding funds...
            </>
          ) : formError ? (
            "Try again"
          ) : (
            "Add funds"
          )}
        </Button>
      </CardFooter>
    </Card>
  );
}

// ------------------------------------------------------------------ step 3

function DoneStep({
  account,
  deposit,
}: {
  account: LinkedAccount;
  deposit: Deposit;
}) {
  const router = useRouter();

  return (
    <Card>
      <CardHeader className="items-center text-center">
        <span className="mx-auto flex size-12 items-center justify-center rounded-full bg-emerald-500/15 text-emerald-700 dark:text-emerald-400">
          <CheckIcon aria-hidden className="size-6" />
        </span>
        <CardTitle className="mt-2 text-xl">You&apos;re all set</CardTitle>
        <CardDescription>
          {account.institutionName} is linked. Your practice wallet holds{" "}
          {formatMoney(deposit.cashBalance)}, ready to trade.
        </CardDescription>
      </CardHeader>
      <CardFooter className="justify-center">
        <Button onClick={() => router.push("/dashboard")}>
          Go to dashboard
          <ArrowRightIcon data-icon="inline-end" />
        </Button>
      </CardFooter>
    </Card>
  );
}
