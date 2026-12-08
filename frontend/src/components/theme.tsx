"use client";

import { useSyncExternalStore } from "react";
import { MonitorIcon, MoonIcon, SunIcon, type LucideIcon } from "lucide-react";
import { ThemeProvider as NextThemes, useTheme } from "next-themes";
import { ToggleGroup, ToggleGroupItem } from "@/components/ui/toggle-group";

/**
 * Light, Dark or System (G8, R2-10). next-themes puts the `dark` class on <html> before the
 * page paints, from the choice saved in this browser (localStorage `theme`, not a
 * credential) or the OS setting when it is System.
 */
export function ThemeProvider({ children }: { children: React.ReactNode }) {
  return (
    <NextThemes
      attribute="class"
      defaultTheme="system"
      enableSystem
      disableTransitionOnChange
    >
      {children}
    </NextThemes>
  );
}

export const THEMES: { value: string; label: string; icon: LucideIcon }[] = [
  { value: "light", label: "Light", icon: SunIcon },
  { value: "dark", label: "Dark", icon: MoonIcon },
  { value: "system", label: "System", icon: MonitorIcon },
];

const noop = () => () => {};

/** The saved choice, or undefined during the server render and hydration. */
export function useThemeChoice() {
  const { theme, setTheme } = useTheme();
  // next-themes only knows the choice in the browser; avoid a mismatch on hydration
  const mounted = useSyncExternalStore(
    noop,
    () => true,
    () => false,
  );
  return { theme: mounted ? theme : undefined, setTheme };
}

/** Segmented Light / Dark / System control, for the Settings page. */
export function ThemeSwitcher() {
  const { theme, setTheme } = useThemeChoice();
  return (
    <ToggleGroup
      type="single"
      value={theme ?? ""}
      onValueChange={(v) => {
        if (v) setTheme(v);
      }}
      aria-label="Theme"
      className="rounded-lg bg-muted p-0.5"
    >
      {THEMES.map(({ value, label, icon: Icon }) => (
        <ToggleGroupItem
          key={value}
          value={value}
          className="gap-1.5 rounded-md px-3 text-sm font-medium text-muted-foreground data-[state=on]:bg-card data-[state=on]:text-foreground data-[state=on]:shadow-sm"
        >
          <Icon aria-hidden className="size-4" />
          {label}
        </ToggleGroupItem>
      ))}
    </ToggleGroup>
  );
}
