import type { Metadata } from "next";
import { AdminView } from "./admin-view";

export const metadata: Metadata = { title: "Admin · Horizon" };

/** Audit log and demo reset, for admins only (FR-12). */
export default function AdminPage() {
  return <AdminView />;
}
