"use client";

import { useEffect, useState } from "react";
import { api, ApiError } from "@/lib/api/client";

type Health = { status: string; service: string };

/** Proves the browser -> Next.js rewrite -> Spring Boot path works (integration test step 1). */
export function SystemStatus() {
  const [state, setState] = useState<string>("Checking backend...");

  useEffect(() => {
    api
      .get<Health>("/health")
      .then((h) => setState(`Backend: ${h.status}`))
      .catch((e: unknown) =>
        setState(
          e instanceof ApiError
            ? `Backend unavailable (${e.status}): ${e.message}`
            : "Backend unreachable",
        ),
      );
  }, []);

  return (
    <p className="text-sm text-muted-foreground" aria-live="polite">
      {state}
    </p>
  );
}
