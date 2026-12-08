import type { Metadata } from "next";
import { SettingsView } from "./settings-view";

export const metadata: Metadata = { title: "Settings · Horizon" };

/** Account settings: name, password, sessions and the linked bank (F5). */
export default function SettingsPage() {
  return <SettingsView />;
}
