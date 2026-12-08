"use client";

import Link from "next/link";
import { ChevronsUpDownIcon, LogOutIcon, SettingsIcon } from "lucide-react";
import { Avatar, AvatarFallback } from "@/components/ui/avatar";
import { Button } from "@/components/ui/button";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuRadioGroup,
  DropdownMenuRadioItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import { useCurrentUser, useSession } from "./session-provider";
import { THEMES, useThemeChoice } from "./theme";

function initials(name: string) {
  const parts = name.trim().split(/\s+/).filter(Boolean);
  const letters =
    parts.length > 1 ? parts[0][0] + parts[1][0] : name.slice(0, 2);
  return letters.toUpperCase() || "?";
}

/**
 * Account menu with the signed-in user, Settings and Log out (FR-01, TC006). In the sidebar
 * (`showName`) it is a full-width button with name, email and a chevron, so it reads as a
 * menu (R2-4). Elsewhere it is the avatar alone, at the top right of the page.
 */
export function UserMenu({ showName = false }: { showName?: boolean }) {
  const user = useCurrentUser();
  const { logout } = useSession();
  const { theme, setTheme } = useThemeChoice();

  return (
    <DropdownMenu>
      <DropdownMenuTrigger asChild>
        {showName ? (
          <Button
            variant="ghost"
            className="h-auto w-full justify-start gap-2.5 px-2 py-2 text-left data-[state=open]:bg-sidebar-accent"
            aria-label={`Account menu for ${user.displayName}`}
          >
            <Avatar>
              <AvatarFallback>{initials(user.displayName)}</AvatarFallback>
            </Avatar>
            <span className="flex min-w-0 flex-1 flex-col">
              <span className="truncate text-sm font-medium">
                {user.displayName}
              </span>
              <span className="truncate text-xs font-normal text-muted-foreground">
                {user.email}
              </span>
            </span>
            <ChevronsUpDownIcon
              aria-hidden
              className="ml-auto size-4 text-muted-foreground"
            />
          </Button>
        ) : (
          <Button
            variant="ghost"
            size="icon"
            className="rounded-full ring-1 ring-border hover:ring-primary/50 data-[state=open]:ring-primary"
            aria-label={`Account menu for ${user.displayName}`}
          >
            <Avatar size="sm">
              <AvatarFallback>{initials(user.displayName)}</AvatarFallback>
            </Avatar>
          </Button>
        )}
      </DropdownMenuTrigger>
      <DropdownMenuContent
        side={showName ? "top" : "bottom"}
        align={showName ? "start" : "end"}
        className={
          showName ? "w-(--radix-dropdown-menu-trigger-width) min-w-56" : "w-60"
        }
      >
        <DropdownMenuLabel className="flex items-center gap-2.5">
          <Avatar>
            <AvatarFallback>{initials(user.displayName)}</AvatarFallback>
          </Avatar>
          <span className="flex min-w-0 flex-col">
            <span className="truncate font-medium text-foreground">
              {user.displayName}
            </span>
            <span className="truncate font-normal">{user.email}</span>
          </span>
        </DropdownMenuLabel>
        <DropdownMenuSeparator />
        <DropdownMenuItem asChild>
          <Link href="/settings">
            <SettingsIcon />
            Settings
          </Link>
        </DropdownMenuItem>
        <DropdownMenuSeparator />
        <DropdownMenuLabel className="text-xs">Theme</DropdownMenuLabel>
        <DropdownMenuRadioGroup value={theme} onValueChange={setTheme}>
          {THEMES.map(({ value, label, icon: Icon }) => (
            <DropdownMenuRadioItem
              key={value}
              value={value}
              // Keep the menu open so the change can be seen
              onSelect={(e) => e.preventDefault()}
            >
              <Icon />
              {label}
            </DropdownMenuRadioItem>
          ))}
        </DropdownMenuRadioGroup>
        <DropdownMenuSeparator />
        <DropdownMenuItem variant="destructive" onSelect={() => void logout()}>
          <LogOutIcon />
          Log out
        </DropdownMenuItem>
      </DropdownMenuContent>
    </DropdownMenu>
  );
}
