import { cn } from "@/lib/utils";

/** Horizon mark: a rising sun over the horizon line, drawn in the primary colour. */
export function LogoMark({ className }: { className?: string }) {
  return (
    <svg
      viewBox="0 0 32 32"
      aria-hidden
      className={cn("size-8 shrink-0", className)}
    >
      <rect width="32" height="32" rx="9" fill="var(--primary)" />
      <path
        d="M9 20a7 7 0 0 1 14 0"
        fill="none"
        stroke="var(--primary-foreground)"
        strokeWidth="2.4"
        strokeLinecap="round"
      />
      <path
        d="M6.5 23.5h19"
        stroke="var(--primary-foreground)"
        strokeWidth="2.4"
        strokeLinecap="round"
      />
      <path
        d="M16 9.5v2.6M9.6 12.2l1.7 1.7M22.4 12.2l-1.7 1.7"
        stroke="var(--primary-foreground)"
        strokeWidth="2"
        strokeLinecap="round"
        opacity="0.75"
      />
    </svg>
  );
}

/** Mark plus wordmark. */
export function Logo({ className }: { className?: string }) {
  return (
    <span className={cn("inline-flex items-center gap-2.5", className)}>
      <LogoMark />
      <span className="text-lg font-semibold tracking-tight">Horizon</span>
    </span>
  );
}
