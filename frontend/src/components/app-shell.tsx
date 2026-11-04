import Link from "next/link";
import { MobileNav, SidebarNav } from "./app-nav";
import { DisclaimerBanner } from "./disclaimer-banner";
import { UserMenu } from "./user-menu";

/** Shared shell for every authenticated screen (Figure 5). */
export function AppShell({ children }: { children: React.ReactNode }) {
  return (
    <div className="flex min-h-screen">
      <aside className="hidden w-60 shrink-0 flex-col gap-6 border-r bg-sidebar p-4 text-sidebar-foreground md:flex">
        <Link href="/dashboard" className="px-2.5 text-lg font-semibold">
          Horizon
        </Link>
        <SidebarNav />
        <div className="mt-auto">
          <UserMenu showName />
        </div>
      </aside>
      <div className="flex min-w-0 flex-1 flex-col">
        <header className="flex items-center justify-between border-b px-4 py-3 md:hidden">
          <Link href="/dashboard" className="text-lg font-semibold">
            Horizon
          </Link>
          <div className="flex items-center gap-2">
            <UserMenu />
            <MobileNav />
          </div>
        </header>
        <div className="flex flex-1 flex-col gap-6 p-4 md:p-8">
          <DisclaimerBanner />
          <main>{children}</main>
        </div>
      </div>
    </div>
  );
}
