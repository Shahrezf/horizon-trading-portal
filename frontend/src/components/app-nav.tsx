"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import {
  BotIcon,
  ChartCandlestickIcon,
  LayoutDashboardIcon,
  MenuIcon,
  WalletIcon,
  type LucideIcon,
} from "lucide-react";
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

function isActive(pathname: string, href: string) {
  return pathname === href || pathname.startsWith(`${href}/`);
}

/** Vertical nav for the desktop sidebar. */
export function SidebarNav() {
  const pathname = usePathname();

  return (
    <nav aria-label="Main" className="flex flex-col gap-1">
      {NAV.map(({ href, label, icon: Icon, comingIn }) =>
        comingIn ? (
          <Button key={href} variant="ghost" disabled className="justify-start">
            <Icon />
            {label}
            <Badge variant="outline" className="ml-auto">
              {comingIn}
            </Badge>
          </Button>
        ) : (
          <Button
            key={href}
            asChild
            variant={isActive(pathname, href) ? "secondary" : "ghost"}
            className="justify-start"
          >
            <Link
              href={href}
              aria-current={isActive(pathname, href) ? "page" : undefined}
            >
              <Icon />
              {label}
            </Link>
          </Button>
        ),
      )}
    </nav>
  );
}

/** Menu button for small screens, where the sidebar is hidden. */
export function MobileNav() {
  return (
    <DropdownMenu>
      <DropdownMenuTrigger asChild>
        <Button variant="outline" size="icon" aria-label="Open navigation">
          <MenuIcon />
        </Button>
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end" className="w-48">
        {NAV.map(({ href, label, icon: Icon, comingIn }) =>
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
