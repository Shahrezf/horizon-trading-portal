import type { Metadata } from "next";
import { safeNext } from "../safe-next";
import { RegisterForm } from "./register-form";

export const metadata: Metadata = { title: "Create account · Horizon" };

export default async function RegisterPage({
  searchParams,
}: {
  searchParams: Promise<{ next?: string | string[] }>;
}) {
  const { next } = await searchParams;
  return <RegisterForm next={safeNext(next)} />;
}
