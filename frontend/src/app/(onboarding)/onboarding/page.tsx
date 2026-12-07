import type { Metadata } from "next";
import { OnboardingFlow } from "./onboarding-flow";

export const metadata: Metadata = { title: "Get set up · Horizon" };

/** Link the sandbox bank, fund the practice wallet, done (FR-02, FR-03, T12). */
export default function OnboardingPage() {
  return <OnboardingFlow />;
}
