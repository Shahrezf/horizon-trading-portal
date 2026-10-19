import Link from "next/link";
import { DisclaimerBanner } from "@/components/disclaimer-banner";
import { SystemStatus } from "@/components/system-status";

export default function Home() {
  return (
    <main className="mx-auto flex min-h-screen max-w-2xl flex-col gap-6 px-4 py-16">
      <DisclaimerBanner />
      <h1 className="text-3xl font-semibold">Horizon</h1>
      <p className="text-slate-600 dark:text-slate-400">
        Learn to trade crypto with simulated money.
      </p>
      <SystemStatus />
      <nav className="flex gap-4 text-sm">
        <Link className="underline" href="/login">
          Log in
        </Link>
        <Link className="underline" href="/register">
          Create account
        </Link>
        <Link className="underline" href="/dashboard">
          Dashboard
        </Link>
      </nav>
    </main>
  );
}
