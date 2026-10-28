"use client";

import { useCurrentUser } from "@/components/session-provider";

export function DashboardGreeting() {
  const user = useCurrentUser();

  return (
    <div>
      <h1 className="text-2xl font-semibold">Welcome, {user.displayName}</h1>
      <p className="mt-1 text-sm text-muted-foreground">
        Your practice portfolio at a glance.
      </p>
    </div>
  );
}
