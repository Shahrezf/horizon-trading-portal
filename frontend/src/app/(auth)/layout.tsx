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
      <aside className="bg-horizon-deep relative hidden overflow-hidden text-white lg:flex lg:flex-col lg:p-12">
        <HorizonArt />
        <Link
          href="/"
          className="relative w-fit [&_path]:stroke-[oklch(0.42_0.17_264)] [&_rect]:fill-white"
        >
          <Logo />
        </Link>
        {/* Copy sits in the top half so the chart below never runs behind it */}
        <div className="relative mt-16 max-w-md xl:mt-20">
          <h2 className="text-4xl leading-tight font-semibold tracking-tight">
            Learn to trade crypto before you spend a cent.
          </h2>
          <ul className="mt-10 flex flex-col gap-6">
            {POINTS.map(({ icon: Icon, title, text }) => (
              <li key={title} className="flex gap-4">
                <span className="flex size-10 shrink-0 items-center justify-center rounded-lg bg-white/12 ring-1 ring-white/20">
                  <Icon aria-hidden className="size-5" />
                </span>
                <span>
                  <span className="block font-medium">{title}</span>
                  <span className="block text-sm text-white/75">{text}</span>
                </span>
              </li>
            ))}
          </ul>
        </div>
        <p className="relative mt-auto text-xs text-white/70">
          INFO 4290 · Team 6
        </p>
      </aside>

      <main className="bg-horizon flex flex-col justify-center gap-6 px-4 py-12 sm:px-12">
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

/** Decorative rising line and horizon glow along the bottom of the brand panel. */
function HorizonArt() {
  return (
    <svg
      aria-hidden
      viewBox="0 0 600 800"
      preserveAspectRatio="xMidYMax slice"
      className="pointer-events-none absolute inset-0 size-full"
    >
      <defs>
        <radialGradient id="glow" cx="85%" cy="100%" r="65%">
          <stop offset="0%" stopColor="white" stopOpacity="0.2" />
          <stop offset="100%" stopColor="white" stopOpacity="0" />
        </radialGradient>
        <linearGradient id="fade" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor="white" stopOpacity="0.16" />
          <stop offset="100%" stopColor="white" stopOpacity="0" />
        </linearGradient>
      </defs>
      <rect width="600" height="800" fill="url(#glow)" />
      <path
        d="M0 760 L60 748 L110 756 L170 726 L230 736 L290 698 L340 710 L400 670 L455 678 L510 640 L600 608 L600 800 L0 800 Z"
        fill="url(#fade)"
      />
      <path
        d="M0 760 L60 748 L110 756 L170 726 L230 736 L290 698 L340 710 L400 670 L455 678 L510 640 L600 608"
        fill="none"
        stroke="white"
        strokeOpacity="0.5"
        strokeWidth="2.5"
        strokeLinejoin="round"
      />
      <circle cx="510" cy="640" r="5" fill="white" />
    </svg>
  );
}
