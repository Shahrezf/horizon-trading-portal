import type { Metadata } from "next";
import { Geist, Geist_Mono } from "next/font/google";
import { cn } from "@/lib/utils";
import { Toaster } from "@/components/ui/sonner";
import { ServerWakingNotice } from "@/components/server-waking-notice";
import "./globals.css";

// Downloaded at build time and self-hosted by next/font; the browser never calls Google.
const geist = Geist({ subsets: ["latin"], variable: "--font-sans" });
const geistMono = Geist_Mono({ subsets: ["latin"], variable: "--font-mono" });

export const metadata: Metadata = {
  title: "Horizon",
  description:
    "Practice crypto trading with simulated money. Not financial advice.",
};

export default function RootLayout({
  children,
}: {
  children: React.ReactNode;
}) {
  return (
    <html
      lang="en"
      className={cn("font-sans", geist.variable, geistMono.variable)}
    >
      <body>
        {children}
        <ServerWakingNotice />
        <Toaster />
      </body>
    </html>
  );
}
