import Link from "next/link";
import {
  CandlestickChartIcon,
  ShieldCheckIcon,
  WalletIcon,
} from "lucide-react";
import { DisclaimerBanner } from "@/components/disclaimer-banner";
import { Logo } from "@/components/brand/logo";

const POINTS = [
  {
    icon: WalletIcon,
    title: "A practice wallet",
    text: "Fund a simulated wallet and trade without risking anything real.",
  },
  {
    icon: CandlestickChartIcon,
    title: "Live market prices",
    text: "Bitcoin, Ethereum and eight more coins, priced from CoinGecko.",
  },
  {
    icon: ShieldCheckIcon,
    title: "Built to be safe",
    text: "No real money ever moves, and nothing here is financial advice.",
  },
];

export default function AuthLayout({
  children,
}: {
  children: React.ReactNode;
}) {
  return (
    <div className="grid min-h-screen lg:grid-cols-[1fr_minmax(0,34rem)]">
      <aside className="relative hidden overflow-hidden bg-primary text-primary-foreground lg:flex lg:flex-col lg:justify-between lg:p-12">
        <HorizonArt />
        <Link
          href="/"
          className="relative w-fit [&_rect]:fill-primary-foreground [&_path]:stroke-primary"
        >
          <Logo />
        </Link>
        <div className="relative max-w-md">
          <h2 className="text-4xl leading-tight font-semibold tracking-tight">
            Learn to trade crypto before you spend a cent.
          </h2>
          <ul className="mt-10 flex flex-col gap-6">
            {POINTS.map(({ icon: Icon, title, text }) => (
              <li key={title} className="flex gap-4">
                <span className="flex size-10 shrink-0 items-center justify-center rounded-lg bg-primary-foreground/12 ring-1 ring-primary-foreground/20">
                  <Icon aria-hidden className="size-5" />
                </span>
                <span>
                  <span className="block font-medium">{title}</span>
                  <span className="block text-sm text-primary-foreground/75">
                    {text}
                  </span>
                </span>
              </li>
            ))}
          </ul>
        </div>
        <p className="relative text-xs text-primary-foreground/60">
          INFO 4290 · Team 6 · Practice mode only
        </p>
      </aside>

      <main className="flex flex-col justify-center gap-6 px-4 py-12 sm:px-12">
        <div className="mx-auto flex w-full max-w-sm flex-col gap-6">
          <Link href="/" className="w-fit lg:hidden">
            <Logo />
          </Link>
          <DisclaimerBanner />
          {children}
        </div>
      </main>
    </div>
  );
}

/** Decorative rising line and horizon glow behind the brand panel. */
function HorizonArt() {
  return (
    <svg
      aria-hidden
      viewBox="0 0 600 800"
      preserveAspectRatio="xMidYMax slice"
      className="pointer-events-none absolute inset-0 size-full"
    >
      <defs>
        <radialGradient id="glow" cx="80%" cy="100%" r="70%">
          <stop offset="0%" stopColor="white" stopOpacity="0.28" />
          <stop offset="100%" stopColor="white" stopOpacity="0" />
        </radialGradient>
        <linearGradient id="fade" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor="white" stopOpacity="0.22" />
          <stop offset="100%" stopColor="white" stopOpacity="0" />
        </linearGradient>
      </defs>
      <rect width="600" height="800" fill="url(#glow)" />
      <path
        d="M0 690 L60 672 L110 684 L170 640 L230 655 L290 600 L340 618 L400 560 L455 572 L510 515 L600 470 L600 800 L0 800 Z"
        fill="url(#fade)"
      />
      <path
        d="M0 690 L60 672 L110 684 L170 640 L230 655 L290 600 L340 618 L400 560 L455 572 L510 515 L600 470"
        fill="none"
        stroke="white"
        strokeOpacity="0.55"
        strokeWidth="2.5"
        strokeLinejoin="round"
      />
      <circle cx="510" cy="515" r="5" fill="white" />
    </svg>
  );
}
