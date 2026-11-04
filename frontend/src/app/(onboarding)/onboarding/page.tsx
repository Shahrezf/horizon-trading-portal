import { DisclaimerBanner } from "@/components/disclaimer-banner";

export default function OnboardingPage() {
  return (
    <main className="mx-auto max-w-xl px-4 py-16">
      <DisclaimerBanner />
      <h1 className="mt-6 text-2xl font-semibold">Get set up</h1>
      <p className="mt-2 text-sm text-muted-foreground">
        Link a mock bank and fund your practice wallet. Arrives in T12 (FR-02,
        FR-03).
      </p>
    </main>
  );
}
