import { AppShell } from "@/components/app-shell";
import { SessionGate, SessionProvider } from "@/components/session-provider";

export default function AppLayout({ children }: { children: React.ReactNode }) {
  return (
    <SessionProvider>
      <SessionGate>
        <AppShell>{children}</AppShell>
      </SessionGate>
    </SessionProvider>
  );
}
