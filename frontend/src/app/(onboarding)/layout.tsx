import Link from "next/link";
import { DisclaimerBanner } from "@/components/disclaimer-banner";
import { Logo } from "@/components/brand/logo";
import { CurrencyProvider } from "@/components/currency-provider";
import { SessionGate, SessionProvider } from "@/components/session-provider";
import { UserMenu } from "@/components/user-menu";

/**
 * Signed-in, verified users who have not finished setup (FR-02, FR-03). No app
 * navigation yet: the only ways out are finishing onboarding or logging out.
 */
export default function OnboardingLayout({
  children,
}: {
  children: React.ReactNode;
}) {
  return (
    <SessionProvider>
      <SessionGate requireOnboarded={false}>
        <CurrencyProvider usdOnly>
          <div className="bg-horizon flex min-h-screen flex-col">
            <header className="flex items-center justify-between px-4 py-4 sm:px-8">
              <Link href="/" className="w-fit">
                <Logo />
              </Link>
              <UserMenu />
            </header>
            <main className="mx-auto flex w-full max-w-md flex-col gap-6 px-4 pt-4 pb-16">
              <DisclaimerBanner />
              {children}
            </main>
          </div>
        </CurrencyProvider>
      </SessionGate>
    </SessionProvider>
  );
}
