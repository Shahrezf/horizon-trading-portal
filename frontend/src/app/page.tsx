import Link from "next/link";
import { DisclaimerBanner } from "@/components/disclaimer-banner";
import { Button } from "@/components/ui/button";
import { SystemStatus } from "@/components/system-status";

export default function Home() {
  return (
    <main className="mx-auto flex min-h-screen max-w-2xl flex-col gap-6 px-4 py-16">
      <DisclaimerBanner />
      <h1 className="text-3xl font-semibold">Horizon</h1>
      <p className="text-muted-foreground">
        Learn to trade crypto with simulated money.
      </p>
      <SystemStatus />
      <nav className="flex flex-wrap gap-2">
        <Button asChild>
          <Link href="/login">Log in</Link>
        </Button>
        <Button asChild variant="outline">
          <Link href="/register">Create account</Link>
        </Button>
        <Button asChild variant="ghost">
          <Link href="/dashboard">Dashboard</Link>
        </Button>
      </nav>
    </main>
  );
}
