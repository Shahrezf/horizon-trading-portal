import Link from "next/link";
import {
  ArrowRightIcon,
  BotIcon,
  ChartCandlestickIcon,
  ChartLineIcon,
  CheckIcon,
  LayoutDashboardIcon,
  LockKeyholeIcon,
  RepeatIcon,
  UserPlusIcon,
  WalletIcon,
  type LucideIcon,
} from "lucide-react";
import { DisclaimerBanner } from "@/components/disclaimer-banner";
import { Logo } from "@/components/brand/logo";
import { SampleDataBadge } from "@/components/sample-data-badge";
import { SystemStatus } from "@/components/system-status";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";

type Feature = {
  icon: LucideIcon;
  title: string;
  text: string;
  soon?: boolean;
};

const FEATURES: Feature[] = [
  {
    icon: ChartCandlestickIcon,
    title: "Live market prices",
    text: "Bitcoin, Ethereum and eight more coins, priced from CoinGecko and refreshed throughout the day.",
  },
  {
    icon: ChartLineIcon,
    title: "Clear, interactive charts",
    text: "Switch between ranges from one day to one year and see how each coin has moved.",
  },
  {
    icon: LayoutDashboardIcon,
    title: "Portfolio dashboard",
    text: "Your holdings, allocation and performance in one place, so progress is easy to follow.",
  },
  {
    icon: WalletIcon,
    title: "Practice wallet",
    text: "Link a mock bank and fund a simulated wallet. Nothing real is ever charged.",
    soon: true,
  },
  {
    icon: RepeatIcon,
    title: "Simulated trades",
    text: "Buy and sell at market prices, review the order and keep a receipt for every trade.",
    soon: true,
  },
  {
    icon: BotIcon,
    title: "AI learning assistant",
    text: "Ask questions about the market and your portfolio in plain language.",
    soon: true,
  },
];

const STEPS = [
  {
    icon: UserPlusIcon,
    title: "Create a free account",
    text: "Sign up with an email and password. It takes under a minute.",
  },
  {
    icon: WalletIcon,
    title: "Fund your practice wallet",
    text: "Add simulated money from a mock bank. No card or bank details needed.",
  },
  {
    icon: ChartLineIcon,
    title: "Trade and track",
    text: "Follow live prices, place practice trades and watch your portfolio grow.",
  },
];

const SAFETY = [
  "No real money ever moves. Every balance and trade is simulated.",
  "Nothing on Horizon is financial advice. It is a place to learn.",
  "Passwords are hashed and sessions use secure, HttpOnly cookies.",
  "Security events are logged so unusual activity can be reviewed.",
];

export default function Home() {
  return (
    <div className="bg-horizon flex min-h-screen flex-col">
      <SiteHeader />

      <main className="flex-1">
        {/* Hero */}
        <section className="relative overflow-hidden">
          <div aria-hidden className="bg-grid-fade absolute inset-0" />
          <div className="relative mx-auto grid w-full max-w-6xl items-center gap-14 px-4 pt-16 pb-20 sm:px-6 lg:grid-cols-[1.05fr_1fr] lg:pt-24 lg:pb-28">
            <div className="flex flex-col items-start">
              <Badge
                variant="outline"
                className="h-7 gap-2 rounded-full bg-background/60 px-3 text-xs backdrop-blur"
              >
                <span className="size-1.5 rounded-full bg-primary" />
                Practice crypto trading
              </Badge>
              <h1 className="mt-6 text-4xl leading-[1.08] font-semibold tracking-tight sm:text-5xl lg:text-6xl">
                Learn to trade crypto{" "}
                <span className="bg-linear-to-r from-primary to-chart-3 bg-clip-text text-transparent">
                  with simulated money.
                </span>
              </h1>
              <p className="mt-5 max-w-xl text-lg leading-relaxed text-muted-foreground">
                Horizon gives you real market prices, a practice wallet and
                clear charts, so you can build confidence and learn how trading
                works before any real money is involved.
              </p>
              <div className="mt-8 flex flex-wrap gap-3">
                <Button asChild size="lg" className="h-11 px-5 text-base">
                  <Link href="/register">
                    Start practicing
                    <ArrowRightIcon data-icon="inline-end" />
                  </Link>
                </Button>
                <Button
                  asChild
                  size="lg"
                  variant="outline"
                  className="h-11 bg-background/60 px-5 text-base backdrop-blur"
                >
                  <Link href="/dashboard">Go to dashboard</Link>
                </Button>
              </div>
              <DisclaimerBanner className="mt-8 w-full max-w-xl" />
            </div>

            <ProductPreview />
          </div>
        </section>

        {/* Quick facts */}
        <section className="border-y bg-background/50 backdrop-blur">
          <dl className="mx-auto grid w-full max-w-6xl grid-cols-1 divide-y px-4 sm:grid-cols-3 sm:divide-x sm:divide-y-0 sm:px-6">
            {[
              ["10", "coins with live prices"],
              ["$0", "of real money at risk"],
              ["1 day – 1 year", "of price history per coin"],
            ].map(([value, label]) => (
              <div key={label} className="flex flex-col gap-1 py-6 sm:px-8">
                <dt className="order-2 text-sm text-muted-foreground">
                  {label}
                </dt>
                <dd className="figure text-2xl font-semibold tracking-tight">
                  {value}
                </dd>
              </div>
            ))}
          </dl>
        </section>

        {/* Features */}
        <section
          id="features"
          className="mx-auto w-full max-w-6xl scroll-mt-20 px-4 py-20 sm:px-6 lg:py-28"
        >
          <SectionHeading
            eyebrow="Features"
            title="Everything you need to learn with confidence"
            text="Horizon pairs real market data with a safe, simulated account, so every lesson feels like the real thing without the risk."
          />
          <ul className="mt-12 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {FEATURES.map(({ icon: Icon, title, text, soon }) => (
              <li
                key={title}
                className="group rounded-2xl border bg-card/70 p-6 backdrop-blur transition-colors hover:border-primary/40"
              >
                <div className="flex items-center justify-between">
                  <span className="flex size-10 items-center justify-center rounded-xl bg-primary/10 text-primary ring-1 ring-primary/20">
                    <Icon aria-hidden className="size-5" />
                  </span>
                  {soon && (
                    <Badge variant="outline" className="text-muted-foreground">
                      Coming soon
                    </Badge>
                  )}
                </div>
                <h3 className="mt-5 font-semibold">{title}</h3>
                <p className="mt-2 text-sm leading-relaxed text-muted-foreground">
                  {text}
                </p>
              </li>
            ))}
          </ul>
        </section>

        {/* How it works */}
        <section
          id="how-it-works"
          className="scroll-mt-20 border-y bg-background/50 py-20 backdrop-blur lg:py-28"
        >
          <div className="mx-auto w-full max-w-6xl px-4 sm:px-6">
            <SectionHeading
              eyebrow="How it works"
              title="From sign-up to your first trade in three steps"
            />
            <ol className="mt-12 grid gap-8 md:grid-cols-3">
              {STEPS.map(({ icon: Icon, title, text }, i) => (
                <li key={title} className="relative flex flex-col">
                  <div className="flex items-center gap-3">
                    <span className="figure flex size-10 items-center justify-center rounded-full bg-primary text-sm font-semibold text-primary-foreground">
                      {i + 1}
                    </span>
                    <Icon
                      aria-hidden
                      className="size-5 text-muted-foreground"
                    />
                  </div>
                  <h3 className="mt-5 font-semibold">{title}</h3>
                  <p className="mt-2 text-sm leading-relaxed text-muted-foreground">
                    {text}
                  </p>
                </li>
              ))}
            </ol>
          </div>
        </section>

        {/* Safety */}
        <section
          id="safety"
          className="mx-auto grid w-full max-w-6xl scroll-mt-20 items-center gap-12 px-4 py-20 sm:px-6 lg:grid-cols-2 lg:py-28"
        >
          <div>
            <SectionHeading
              align="left"
              eyebrow="Built to be safe"
              title="A risk-free place to learn"
              text="Horizon is a learning tool. It never touches real money and never tells you what to buy."
            />
          </div>
          <ul className="flex flex-col gap-3">
            {SAFETY.map((line) => (
              <li
                key={line}
                className="flex items-start gap-3 rounded-xl border bg-card/70 p-4 backdrop-blur"
              >
                <span className="mt-0.5 flex size-5 shrink-0 items-center justify-center rounded-full bg-gain-soft text-gain">
                  <CheckIcon aria-hidden className="size-3.5" />
                </span>
                <span className="text-sm">{line}</span>
              </li>
            ))}
          </ul>
        </section>

        {/* Call to action */}
        <section className="mx-auto w-full max-w-6xl px-4 pb-20 sm:px-6 lg:pb-28">
          <div className="bg-horizon-deep relative overflow-hidden rounded-3xl px-6 py-14 text-center text-white sm:px-12">
            <div
              aria-hidden
              className="absolute -top-24 left-1/2 size-96 -translate-x-1/2 rounded-full bg-white/10 blur-3xl"
            />
            <LockKeyholeIcon
              aria-hidden
              className="relative mx-auto size-8 text-white/80"
            />
            <h2 className="relative mt-4 text-3xl font-semibold tracking-tight sm:text-4xl">
              Ready to make your first practice trade?
            </h2>
            <p className="relative mx-auto mt-3 max-w-xl text-white/75">
              Create a free account and start learning with simulated money
              today.
            </p>
            <div className="relative mt-8 flex flex-wrap justify-center gap-3">
              <Button
                asChild
                size="lg"
                className="h-11 bg-white px-5 text-base text-[oklch(0.35_0.15_264)] hover:bg-white/90"
              >
                <Link href="/register">
                  Start practicing
                  <ArrowRightIcon data-icon="inline-end" />
                </Link>
              </Button>
              <Button
                asChild
                size="lg"
                variant="ghost"
                className="h-11 px-5 text-base text-white hover:bg-white/10 hover:text-white"
              >
                <Link href="/login">Log in</Link>
              </Button>
            </div>
          </div>
        </section>
      </main>

      <SiteFooter />
    </div>
  );
}

function SiteHeader() {
  return (
    <header className="sticky top-0 z-20 border-b border-transparent bg-background/60 backdrop-blur-md supports-backdrop-filter:bg-background/40">
      <div className="mx-auto flex h-16 w-full max-w-6xl items-center justify-between px-4 sm:px-6">
        <Link href="/" aria-label="Horizon home">
          <Logo />
        </Link>
        <nav
          aria-label="Sections"
          className="hidden items-center gap-7 text-sm text-muted-foreground md:flex"
        >
          <a
            href="#features"
            className="transition-colors hover:text-foreground"
          >
            Features
          </a>
          <a
            href="#how-it-works"
            className="transition-colors hover:text-foreground"
          >
            How it works
          </a>
          <a href="#safety" className="transition-colors hover:text-foreground">
            Safety
          </a>
        </nav>
        <div className="flex items-center gap-2">
          <Button asChild variant="ghost">
            <Link href="/login">Log in</Link>
          </Button>
          <Button asChild>
            <Link href="/register">Create account</Link>
          </Button>
        </div>
      </div>
    </header>
  );
}

function SiteFooter() {
  return (
    <footer className="border-t bg-background/60 backdrop-blur">
      <div className="mx-auto flex w-full max-w-6xl flex-col gap-4 px-4 py-8 text-sm text-muted-foreground sm:flex-row sm:items-center sm:justify-between sm:px-6">
        <div className="flex items-center gap-3">
          <Logo className="[&>span:last-child]:text-base" />
          <span>INFO 4290 · Team 6</span>
        </div>
        <div className="flex flex-col gap-1 sm:items-end">
          <p>Simulated money only. Not financial advice.</p>
          <SystemStatus />
        </div>
      </div>
    </footer>
  );
}

function SectionHeading({
  eyebrow,
  title,
  text,
  align = "center",
}: {
  eyebrow: string;
  title: string;
  text?: string;
  align?: "center" | "left";
}) {
  const centred = align === "center";
  return (
    <div className={centred ? "mx-auto max-w-2xl text-center" : "max-w-xl"}>
      <p className="text-sm font-medium text-primary">{eyebrow}</p>
      <h2 className="mt-3 text-3xl font-semibold tracking-tight sm:text-4xl">
        {title}
      </h2>
      {text && (
        <p className="mt-4 text-lg leading-relaxed text-muted-foreground">
          {text}
        </p>
      )}
    </div>
  );
}

const PREVIEW_COINS = [
  {
    symbol: "BTC",
    name: "Bitcoin",
    price: "$68,420.15",
    change: "+2.4%",
    up: true,
  },
  {
    symbol: "ETH",
    name: "Ethereum",
    price: "$3,512.80",
    change: "+1.1%",
    up: true,
  },
  {
    symbol: "SOL",
    name: "Solana",
    price: "$164.37",
    change: "−0.8%",
    up: false,
  },
];

/** Static picture of the dashboard for the hero. Labelled as sample data. */
function ProductPreview() {
  return (
    <div className="relative">
      <div
        aria-hidden
        className="absolute -inset-6 rounded-[2rem] bg-primary/20 blur-3xl"
      />
      <figure
        aria-label="Preview of the Horizon dashboard"
        className="relative rounded-2xl border bg-card/85 p-5 shadow-2xl shadow-primary/10 backdrop-blur-md"
      >
        <div className="flex items-start justify-between gap-3">
          <div>
            <p className="text-sm text-muted-foreground">Portfolio value</p>
            <p className="figure mt-1 text-3xl font-semibold tracking-tight">
              $12,486.20
            </p>
            <p className="figure mt-1 text-sm font-medium text-gain">
              +$486.20 (+4.05%) this month
            </p>
          </div>
          <SampleDataBadge />
        </div>

        <svg
          aria-hidden
          viewBox="0 0 400 140"
          preserveAspectRatio="none"
          className="mt-5 h-36 w-full"
        >
          <defs>
            <linearGradient id="preview-fill" x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" stopColor="var(--primary)" stopOpacity="0.35" />
              <stop offset="100%" stopColor="var(--primary)" stopOpacity="0" />
            </linearGradient>
          </defs>
          <path
            d="M0 110 L30 104 L60 108 L90 92 L120 96 L150 80 L180 86 L210 66 L240 72 L270 54 L300 60 L330 40 L360 44 L400 22 L400 140 L0 140 Z"
            fill="url(#preview-fill)"
          />
          <path
            d="M0 110 L30 104 L60 108 L90 92 L120 96 L150 80 L180 86 L210 66 L240 72 L270 54 L300 60 L330 40 L360 44 L400 22"
            fill="none"
            stroke="var(--primary)"
            strokeWidth="2.5"
            strokeLinejoin="round"
            vectorEffect="non-scaling-stroke"
          />
        </svg>

        <ul className="mt-4 divide-y rounded-xl border bg-background/50">
          {PREVIEW_COINS.map((c) => (
            <li
              key={c.symbol}
              className="flex items-center justify-between px-4 py-3 text-sm"
            >
              <span className="flex items-center gap-3">
                <span className="flex size-8 items-center justify-center rounded-full bg-muted text-xs font-semibold">
                  {c.symbol}
                </span>
                <span className="font-medium">{c.name}</span>
              </span>
              <span className="flex items-center gap-3">
                <span className="figure">{c.price}</span>
                <span
                  className={
                    c.up
                      ? "figure w-14 rounded-md bg-gain-soft px-1.5 py-0.5 text-center text-xs font-medium text-gain"
                      : "figure w-14 rounded-md bg-loss-soft px-1.5 py-0.5 text-center text-xs font-medium text-loss"
                  }
                >
                  {c.change}
                </span>
              </span>
            </li>
          ))}
        </ul>
      </figure>
    </div>
  );
}
