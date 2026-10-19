import type { Metadata } from "next";
import "./globals.css";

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
    <html lang="en">
      <body>{children}</body>
    </html>
  );
}
