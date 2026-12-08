"use client";

import { useState, useSyncExternalStore } from "react";
import {
  ChevronLeftIcon,
  ChevronRightIcon,
  RotateCcwIcon,
  ShieldAlertIcon,
} from "lucide-react";
import { toast } from "sonner";
import { EmptyState } from "@/components/empty-state";
import { LoadError } from "@/components/market/load-error";
import { PageHeader } from "@/components/page-header";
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
import { Switch } from "@/components/ui/switch";
import { Skeleton } from "@/components/ui/skeleton";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import {
  AUDIT_PAGE_SIZE,
  resetDemo,
  useAuditLog,
  useDemoStatus,
  type AuditEntry,
  type AuditEventType,
} from "@/lib/api/admin";
import { ApiError } from "@/lib/api/client";
import { formatDateTime } from "@/lib/format";
import { readHideIp, writeHideIp } from "@/lib/hide-ip";

/** Events refused or failed for security reasons; shown in red. */
const SECURITY: AuditEventType[] = [
  "LOGIN_FAILED",
  "LOGIN_RATE_LIMITED",
  "CSRF_REJECTED",
  "FORBIDDEN",
  "REFRESH_REUSE",
  "PASSWORD_CHANGE_FAILED",
  "PASSWORD_RESET_FAILED",
  "EMAIL_VERIFICATION_FAILED",
];

/** Filter options, grouped the way an admin looks for them. */
const FILTERS: { label: string; types: AuditEventType[] }[] = [
  { label: "Security", types: SECURITY },
  {
    label: "Trading",
    types: [
      "TRADE_EXECUTED",
      "TRADE_REJECTED",
      "CONVERSION_EXECUTED",
      "CONVERSION_REJECTED",
    ],
  },
  {
    label: "Banking",
    types: ["BANK_LINKED", "DEPOSIT_COMPLETED", "DEPOSIT_FAILED"],
  },
  {
    label: "Account",
    types: [
      "LOGOUT",
      "LOGOUT_ALL",
      "PROFILE_UPDATED",
      "PASSWORD_CHANGED",
      "PASSWORD_RESET_REQUESTED",
      "PASSWORD_RESET",
      "EMAIL_VERIFICATION_SENT",
      "EMAIL_VERIFIED",
    ],
  },
  {
    label: "Admin",
    types: ["ADMIN_ROLE_GRANTED", "ADMIN_ROLE_REVOKED", "ADMIN_DEMO_RESET"],
  },
];

/**
 * Admin tools (FR-12): the audit log (TC021) and the demo reset. The page always asks the
 * backend, so a non-admin who opens it gets a 403 that is recorded as a security event (TC028).
 */
export function AdminView() {
  const [type, setType] = useState<AuditEventType | "">("");
  const [page, setPage] = useState(0);
  const audit = useAuditLog(type, page);

  if (audit.error?.status === 403) {
    return (
      <div className="flex flex-col gap-6">
        <PageHeader title="Admin" />
        <Card>
          <CardContent>
            <EmptyState
              icon={<ShieldAlertIcon aria-hidden className="size-5" />}
              title="You don't have access to this page"
              description="The admin tools are for Horizon administrators. This attempt has been recorded."
            />
          </CardContent>
        </Card>
      </div>
    );
  }

  return (
    <div className="flex flex-col gap-6">
      <PageHeader
        title="Admin"
        description="Security, trading and admin events, and the demo account."
      />
      <DemoResetCard onReset={audit.reload} />
      <AuditCard
        type={type}
        onType={(t) => {
          setType(t);
          setPage(0);
        }}
        page={page}
        onPage={setPage}
        audit={audit}
      />
    </div>
  );
}

function AuditCard({
  type,
  onType,
  page,
  onPage,
  audit,
}: {
  type: AuditEventType | "";
  onType: (type: AuditEventType | "") => void;
  page: number;
  onPage: (page: number) => void;
  audit: ReturnType<typeof useAuditLog>;
}) {
  const [hideIp, setHideIp] = useHideIp();
  const data = audit.data;
  const pages = data
    ? Math.max(1, Math.ceil(data.totalItems / AUDIT_PAGE_SIZE))
    : 1;

  return (
    <Card className={data?.items.length ? "pb-2" : undefined}>
      <CardHeader className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <CardTitle>Audit log</CardTitle>
          <CardDescription>
            {data
              ? `${data.totalItems.toLocaleString("en-US")} events, newest first`
              : "Newest first"}
          </CardDescription>
        </div>
        <div className="flex flex-wrap items-center gap-4">
          <div className="flex items-center gap-2 text-sm">
            <Switch id="hide-ip" checked={hideIp} onCheckedChange={setHideIp} />
            <label htmlFor="hide-ip" className="text-muted-foreground">
              Hide IP addresses
            </label>
          </div>
          <label className="flex items-center gap-2 text-sm">
            <span className="text-muted-foreground">Event</span>
            <select
              value={type}
              onChange={(e) => onType(e.target.value as AuditEventType | "")}
              className="h-8 rounded-lg border border-input bg-transparent px-2 text-sm focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none dark:bg-input/30"
            >
              <option value="">All events</option>
              {FILTERS.map((group) => (
                <optgroup key={group.label} label={group.label}>
                  {group.types.map((t) => (
                    <option key={t} value={t}>
                      {label(t)}
                    </option>
                  ))}
                </optgroup>
              ))}
            </select>
          </label>
        </div>
      </CardHeader>
      <CardContent className={data?.items.length ? "px-0" : undefined}>
        {audit.error && !data ? (
          <LoadError
            error={audit.error}
            onRetry={audit.reload}
            what="the audit log"
          />
        ) : !data ? (
          <Skeleton className="h-64 rounded-xl" />
        ) : data.items.length === 0 ? (
          <EmptyState
            icon={<ShieldAlertIcon aria-hidden className="size-5" />}
            title="No events"
            description="Nothing of this type has been recorded yet."
          />
        ) : (
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead className="pl-6">When</TableHead>
                <TableHead>Event</TableHead>
                <TableHead>Account</TableHead>
                <TableHead>Details</TableHead>
                <TableHead className="pr-6">IP</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {data.items.map((e) => (
                <AuditRow key={e.id} entry={e} hideIp={hideIp} />
              ))}
            </TableBody>
          </Table>
        )}
      </CardContent>
      {data && data.totalItems > AUDIT_PAGE_SIZE && (
        <CardFooter className="justify-between border-t pt-2">
          <span className="text-xs text-muted-foreground">
            Page {page + 1} of {pages}
          </span>
          <div className="flex gap-1">
            <Button
              variant="ghost"
              size="sm"
              disabled={page === 0}
              onClick={() => onPage(page - 1)}
            >
              <ChevronLeftIcon data-icon="inline-start" />
              Newer
            </Button>
            <Button
              variant="ghost"
              size="sm"
              disabled={page + 1 >= pages}
              onClick={() => onPage(page + 1)}
            >
              Older
              <ChevronRightIcon data-icon="inline-end" />
            </Button>
          </div>
        </CardFooter>
      )}
    </Card>
  );
}

function AuditRow({ entry, hideIp }: { entry: AuditEntry; hideIp: boolean }) {
  const security = SECURITY.includes(entry.eventType);
  const admin = entry.eventType.startsWith("ADMIN_");
  return (
    <TableRow>
      <TableCell className="pl-6 text-xs whitespace-nowrap text-muted-foreground">
        {formatDateTime(entry.createdAt)}
      </TableCell>
      <TableCell>
        <Badge
          variant={security ? "destructive" : admin ? "secondary" : "outline"}
        >
          {label(entry.eventType)}
        </Badge>
      </TableCell>
      <TableCell className="max-w-48 truncate text-sm">
        {entry.userEmail ?? <span className="text-muted-foreground">None</span>}
      </TableCell>
      <TableCell className="max-w-md truncate text-xs text-muted-foreground">
        {details(entry.detail)}
      </TableCell>
      <TableCell className="pr-6 text-xs text-muted-foreground">
        {entry.ip && (
          <span
            className={hideIp ? "blur-sm select-none" : undefined}
            aria-hidden={hideIp || undefined}
          >
            {entry.ip}
          </span>
        )}
        {entry.ip && hideIp && <span className="sr-only">Hidden</span>}
      </TableCell>
    </TableRow>
  );
}

/** Rebuilds the demo account with fresh history ending today (FR-12). */
function DemoResetCard({ onReset }: { onReset: () => void }) {
  const status = useDemoStatus();
  const [confirming, setConfirming] = useState(false);
  const [pending, setPending] = useState(false);
  const demo = status.data;

  async function reset() {
    setPending(true);
    try {
      const r = await resetDemo();
      toast.success(
        `Demo account rebuilt: ${r.trades} trades and ${r.conversions} conversions.`,
      );
      setConfirming(false);
      status.reload();
      onReset();
    } catch (e) {
      toast.error(
        e instanceof ApiError ? e.message : "Could not reset the demo account.",
      );
    } finally {
      setPending(false);
    }
  }

  return (
    <Card>
      <CardHeader>
        <CardTitle>Demo account</CardTitle>
        <CardDescription>
          {!demo
            ? "Checking the demo account..."
            : !demo.configured
              ? "Not set up on this server. Set DEMO_EMAIL and DEMO_PASSWORD to use it."
              : `${demo.email}${demo.exists ? "" : " (not created yet)"}. A reset deletes it and builds 30 days of practice history ending today. No other account is touched.`}
        </CardDescription>
      </CardHeader>
      <CardFooter>
        <Button
          variant="outline"
          size="sm"
          disabled={!demo?.configured || pending}
          onClick={() => setConfirming(true)}
        >
          <RotateCcwIcon data-icon="inline-start" />
          Reset demo data
        </Button>
      </CardFooter>

      <Dialog
        open={confirming}
        onOpenChange={(open) => !pending && setConfirming(open)}
      >
        <DialogContent showCloseButton={!pending}>
          <DialogHeader>
            <DialogTitle>Reset the demo account?</DialogTitle>
            <DialogDescription>
              Its trades, holdings and history are deleted and built again, and
              anyone signed in as the demo user is signed out. This takes a few
              seconds and is recorded in the audit log.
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
              onClick={() => void reset()}
              disabled={pending}
            >
              {pending ? "Resetting..." : "Reset demo data"}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </Card>
  );
}

/** "TRADE_EXECUTED" -> "Trade executed" */
function label(type: string) {
  const words = type.toLowerCase().replaceAll("_", " ");
  return words.charAt(0).toUpperCase() + words.slice(1);
}

/** The detail object as one line: "path: /api/v1/admin/audit · method: GET" */
function details(detail: AuditEntry["detail"]) {
  return Object.entries(detail)
    .map(
      ([k, v]) =>
        `${k}: ${v !== null && typeof v === "object" ? JSON.stringify(v) : String(v)}`,
    )
    .join(" · ");
}

// Hide IP addresses (G4): read from this browser, hidden on the server render and by default
const hideIpListeners = new Set<() => void>();
// The last choice made on this page, so the switch works even when storage refuses writes
let hideIpOverride: boolean | undefined;

function subscribeHideIp(listener: () => void) {
  hideIpListeners.add(listener);
  // Another tab changed it: drop this page's override and read storage again
  const onStorage = () => {
    hideIpOverride = undefined;
    listener();
  };
  window.addEventListener("storage", onStorage);
  return () => {
    hideIpListeners.delete(listener);
    window.removeEventListener("storage", onStorage);
  };
}

function useHideIp(): [boolean, (hide: boolean) => void] {
  const hide = useSyncExternalStore(
    subscribeHideIp,
    () => hideIpOverride ?? readHideIp(window.localStorage),
    () => true,
  );
  const set = (next: boolean) => {
    hideIpOverride = next;
    writeHideIp(window.localStorage, next);
    hideIpListeners.forEach((l) => l());
  };
  return [hide, set];
}
