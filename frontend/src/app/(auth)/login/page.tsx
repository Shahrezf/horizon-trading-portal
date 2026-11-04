import type { Metadata } from "next";
import { safeNext } from "../safe-next";
import { LoginForm } from "./login-form";

export const metadata: Metadata = { title: "Log in · Horizon" };

export default async function LoginPage({
  searchParams,
}: {
  searchParams: Promise<{ next?: string | string[] }>;
}) {
  const { next } = await searchParams;
  return <LoginForm next={safeNext(next)} />;
}
