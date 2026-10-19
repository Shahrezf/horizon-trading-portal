import Link from "next/link";
import { DisclaimerBanner } from "./disclaimer-banner";

const NAV = [
  { href: "/dashboard", label: "Portfolio" },
  { href: "/markets", label: "Markets" },
  { href: "/advisor", label: "AI Advisor" },
];

/** Shared shell for every authenticated screen (Figure 5). */
export function AppShell({ children }: { children: React.ReactNode }) {
  return (
    <div className="flex min-h-screen">
      <aside className="hidden w-56 shrink-0 border-r border-slate-200 p-4 md:block dark:border-slate-800">
        <p className="mb-6 text-lg font-semibold">Horizon</p>
        <nav className="flex flex-col gap-2 text-sm">
          {NAV.map((item) => (
            <Link key={item.href} href={item.href} className="hover:underline">
              {item.label}
            </Link>
          ))}
        </nav>
      </aside>
      <div className="flex flex-1 flex-col gap-6 p-4 md:p-8">
        <DisclaimerBanner />
        <main>{children}</main>
      </div>
    </div>
  );
}
