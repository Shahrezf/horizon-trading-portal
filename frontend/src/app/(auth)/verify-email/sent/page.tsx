import type { Metadata } from "next";
import { SessionProvider } from "@/components/session-provider";
import { CheckEmail } from "./check-email";

export const metadata: Metadata = { title: "Check your email · Horizon" };

export default function CheckEmailPage() {
  return (
    <SessionProvider>
      <CheckEmail />
    </SessionProvider>
  );
}
