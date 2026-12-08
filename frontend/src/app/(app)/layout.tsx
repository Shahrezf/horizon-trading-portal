import { AppShell } from "@/components/app-shell";
import { CurrencyProvider } from "@/components/currency-provider";
import { SessionGate, SessionProvider } from "@/components/session-provider";

export default function AppLayout({ children }: { children: React.ReactNode }) {
  return (
    <SessionProvider>
      <SessionGate>
        <CurrencyProvider>
          <AppShell>{children}</AppShell>
        </CurrencyProvider>
      </SessionGate>
    </SessionProvider>
  );
}
