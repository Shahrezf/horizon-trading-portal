import Link from "next/link";
import { ArrowRightIcon } from "lucide-react";
import { DisclaimerBanner } from "@/components/disclaimer-banner";
import { Logo } from "@/components/brand/logo";
import { Button } from "@/components/ui/button";
import { SystemStatus } from "@/components/system-status";

export default function Home() {
  return (
    <div className="flex min-h-screen flex-col">
      <header className="mx-auto flex w-full max-w-5xl items-center justify-between px-4 py-5">
        <Logo />
        <nav className="flex items-center gap-2">
          <Button asChild variant="ghost">
            <Link href="/login">Log in</Link>
          </Button>
          <Button asChild>
            <Link href="/register">Create account</Link>
          </Button>
        </nav>
      </header>
      <main className="mx-auto flex w-full max-w-5xl flex-1 flex-col justify-center gap-8 px-4 py-16">
        <DisclaimerBanner />
        <div className="max-w-2xl">
          <p className="text-sm font-medium text-primary">
            Practice crypto trading
          </p>
          <h1 className="mt-3 text-4xl font-semibold tracking-tight sm:text-5xl">
            Learn to trade crypto with simulated money.
          </h1>
          <p className="mt-4 text-lg text-muted-foreground">
            Real market prices, a practice wallet and clear charts, so you can
            build confidence before any real money is involved.
          </p>
          <div className="mt-8 flex flex-wrap gap-3">
            <Button asChild size="lg">
              <Link href="/register">
                Start practising
                <ArrowRightIcon data-icon="inline-end" />
              </Link>
            </Button>
            <Button asChild size="lg" variant="outline">
              <Link href="/dashboard">Go to dashboard</Link>
            </Button>
          </div>
        </div>
        <SystemStatus />
      </main>
    </div>
  );
}
