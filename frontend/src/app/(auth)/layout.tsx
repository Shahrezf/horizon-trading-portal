import Link from "next/link";
import { DisclaimerBanner } from "@/components/disclaimer-banner";

export default function AuthLayout({
  children,
}: {
  children: React.ReactNode;
}) {
  return (
    <main className="mx-auto flex min-h-screen w-full max-w-sm flex-col justify-center gap-6 px-4 py-12">
      <Link href="/" className="text-center text-2xl font-semibold">
        Horizon
      </Link>
      <DisclaimerBanner />
      {children}
    </main>
  );
}
