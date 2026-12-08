import Link from "next/link";
import { Badge } from "@/components/ui/badge";
import { Logo } from "@/components/brand/logo";
import { MobileNav, SidebarNav } from "./app-nav";
import { DisclaimerBanner } from "./disclaimer-banner";
import { GuidedTour } from "./guided-tour";
import { SidebarSummary } from "./sidebar-summary";
import { UserMenu } from "./user-menu";

/** Shared shell for every authenticated screen (Figure 5). */
export function AppShell({ children }: { children: React.ReactNode }) {
  return (
    <div className="flex min-h-screen">
      <aside className="sticky top-0 hidden h-screen w-64 shrink-0 flex-col border-r bg-sidebar text-sidebar-foreground md:flex">
        <div className="flex h-16 items-center gap-2 border-b px-5">
          <Link href="/dashboard" aria-label="Horizon dashboard">
            <Logo />
          </Link>
          <Badge variant="outline" className="ml-auto text-muted-foreground">
            Practice
          </Badge>
        </div>
        <div className="flex flex-1 flex-col gap-6 overflow-y-auto p-3">
          <div className="flex flex-col gap-1">
            <p className="px-3 pb-1 text-[0.7rem] font-semibold tracking-wider text-muted-foreground uppercase">
              Menu
            </p>
            <SidebarNav />
          </div>
          <div data-tour="summary">
            <SidebarSummary />
          </div>
        </div>
        <div className="border-t p-3">
          <UserMenu showName />
        </div>
      </aside>
      <div className="flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-20 flex h-14 items-center justify-between border-b bg-background/85 px-4 backdrop-blur md:hidden">
          <Link href="/dashboard" aria-label="Horizon dashboard">
            <Logo />
          </Link>
          <div className="flex items-center gap-2">
            <div data-tour="account">
              <UserMenu />
            </div>
            <MobileNav />
          </div>
        </header>
        <div className="mx-auto flex w-full max-w-7xl flex-1 flex-col gap-6 px-4 py-6 md:px-8 md:py-8">
          <div className="flex items-start gap-4">
            <div data-tour="practice" className="flex-1">
              <DisclaimerBanner />
            </div>
            {/* Account menu at the top right on desktop too (R2-4); mobile has it in the header */}
            <div data-tour="account" className="hidden md:block">
              <UserMenu />
            </div>
          </div>
          <main className="min-w-0">{children}</main>
          <GuidedTour />
        </div>
      </div>
    </div>
  );
}
