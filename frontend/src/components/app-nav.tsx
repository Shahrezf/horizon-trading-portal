"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import {
  BotIcon,
  ChartCandlestickIcon,
  LayoutDashboardIcon,
  MenuIcon,
  ShieldIcon,
  WalletIcon,
  type LucideIcon,
} from "lucide-react";
import { useCurrentUser } from "@/components/session-provider";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";

type NavItem = {
  href: string;
  label: string;
  icon: LucideIcon;
  /** Shown but not clickable until the feature ships. */
  comingIn?: string;
};

const NAV: NavItem[] = [
  { href: "/dashboard", label: "Dashboard", icon: LayoutDashboardIcon },
  { href: "/markets", label: "Markets", icon: ChartCandlestickIcon },
  { href: "/portfolio", label: "Portfolio", icon: WalletIcon },
  { href: "/advisor", label: "AI Advisor", icon: BotIcon, comingIn: "v2" },
];

/** Shown only to admins (FR-12). The backend checks the role on every admin call. */
const ADMIN_ITEM: NavItem = {
  href: "/admin",
  label: "Admin",
  icon: ShieldIcon,
};

function useNavItems(): NavItem[] {
  const user = useCurrentUser();
  return user.role === "ADMIN" ? [...NAV, ADMIN_ITEM] : NAV;
}

function isActive(pathname: string, href: string) {
  return pathname === href || pathname.startsWith(`${href}/`);
}

/** Vertical nav for the desktop sidebar. */
export function SidebarNav() {
  const pathname = usePathname();
  const items = useNavItems();

  return (
    <nav aria-label="Main" className="flex flex-col gap-0.5">
      {items.map(({ href, label, icon: Icon, comingIn }) =>
        comingIn ? (
          <span
            key={href}
            aria-disabled
            className="flex h-9 items-center gap-3 rounded-lg px-3 text-sm text-muted-foreground/70"
          >
            <Icon aria-hidden className="size-4" />
            {label}
            <Badge variant="outline" className="ml-auto">
              {comingIn}
            </Badge>
          </span>
        ) : (
          <Link
            key={href}
            href={href}
            data-tour={`nav-${href.slice(1)}`}
            aria-current={isActive(pathname, href) ? "page" : undefined}
            className="flex h-9 items-center gap-3 rounded-lg px-3 text-sm font-medium text-sidebar-foreground/80 transition-colors hover:bg-sidebar-accent/60 hover:text-sidebar-foreground focus-visible:ring-2 focus-visible:ring-sidebar-ring focus-visible:outline-none aria-[current=page]:bg-sidebar-accent aria-[current=page]:text-sidebar-accent-foreground"
          >
            <Icon aria-hidden className="size-4" />
            {label}
          </Link>
        ),
      )}
    </nav>
  );
}

/** Menu button for small screens, where the sidebar is hidden. */
export function MobileNav() {
  const items = useNavItems();
  return (
    <DropdownMenu>
      <DropdownMenuTrigger asChild>
        <Button
          variant="outline"
          size="icon"
          aria-label="Open navigation"
          data-tour="mobile-nav"
        >
          <MenuIcon />
        </Button>
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end" className="w-48">
        {items.map(({ href, label, icon: Icon, comingIn }) =>
          comingIn ? (
            <DropdownMenuItem key={href} disabled>
              <Icon />
              {label}
              <Badge variant="outline" className="ml-auto">
                {comingIn}
              </Badge>
            </DropdownMenuItem>
          ) : (
            <DropdownMenuItem key={href} asChild>
              <Link href={href}>
                <Icon />
                {label}
              </Link>
            </DropdownMenuItem>
          ),
        )}
      </DropdownMenuContent>
    </DropdownMenu>
  );
}
