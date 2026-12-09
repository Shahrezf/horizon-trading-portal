"use client";

import { useEffect, useRef } from "react";
import { usePathname, useRouter } from "next/navigation";
import { driver, type DriveStep } from "driver.js";
import "driver.js/dist/driver.css";
import { useCurrentUser, useSession } from "@/components/session-provider";
import { api, type CurrentUser } from "@/lib/api/client";
import { findVisible, placeSteps, TOUR_STEPS } from "@/lib/tour";

/** Lets the dashboard lay out (header, cards) before the first step measures it. */
const START_DELAY_MS = 400;

/**
 * The guided tour (G10, NFR-07, TC030). Shown once on the dashboard for a new user; finishing
 * or skipping it is saved on the account (POST /auth/me/tour), so other devices skip it too.
 * Settings restarts it with /dashboard?tour=1. Arrow keys move between steps, Escape skips.
 */
export function GuidedTour() {
  const user = useCurrentUser();
  const { updateUser } = useSession();
  const pathname = usePathname();
  const router = useRouter();
  const running = useRef(false);
  const seen = useRef(user.tourSeen);

  // Declared before the start effect, so it has the latest value when that runs
  useEffect(() => {
    seen.current = user.tourSeen;
  }, [user.tourSeen]);

  useEffect(() => {
    if (pathname !== "/dashboard" || running.current) return;
    const restart =
      new URLSearchParams(window.location.search).get("tour") === "1";
    if (seen.current && !restart) return;

    const timer = window.setTimeout(() => {
      const steps: DriveStep[] = placeSteps(TOUR_STEPS, findVisible).map(
        ({ element, title, description }) => ({
          element,
          popover: { title, description },
        }),
      );
      running.current = true;
      const tour = driver({
        steps,
        showProgress: true,
        progressText: "{{current}} of {{total}}",
        nextBtnText: "Next",
        prevBtnText: "Back",
        doneBtnText: "Done",
        closeBtnLabel: "Skip tour",
        popoverClass: "horizon-tour",
        stagePadding: 6,
        stageRadius: 10,
        overlayOpacity: 0.55,
        smoothScroll: true,
        onPopoverRender: (popover, { state }) => {
          // Nothing to go back to on the first step. The popover is reused, so reset it on the others
          popover.previousButton.style.display =
            state.activeIndex === 0 ? "none" : "";
          // A visible Skip on every step but the last, as well as the close button
          if (state.activeIndex === steps.length - 1) return;
          const skip = document.createElement("button");
          skip.type = "button";
          skip.textContent = "Skip tour";
          skip.className = "horizon-tour-skip";
          skip.addEventListener("click", () => tour.destroy());
          popover.footer.prepend(skip);
        },
        onDestroyed: () => {
          running.current = false;
          if (restart) router.replace("/dashboard");
          if (seen.current) return;
          seen.current = true;
          api
            .post<CurrentUser>("/auth/me/tour")
            .then(updateUser)
            // Not saved: the tour shows again next time, which is harmless
            .catch(() => undefined);
        },
      });
      tour.drive();
    }, START_DELAY_MS);
    return () => window.clearTimeout(timer);
  }, [pathname, router, updateUser]);

  return null;
}
