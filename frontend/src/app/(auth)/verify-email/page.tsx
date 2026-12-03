import type { Metadata } from "next";
import { VerifyEmail } from "./verify-email";

export const metadata: Metadata = {
  title: "Verify your email · Horizon",
  // The token is in this page's URL; never send it to another site as a Referer
  referrer: "no-referrer",
};

export default async function VerifyEmailPage({
  searchParams,
}: {
  searchParams: Promise<{ token?: string | string[] }>;
}) {
  const { token } = await searchParams;
  const value = Array.isArray(token) ? token[0] : token;
  return <VerifyEmail token={value ?? ""} />;
}
