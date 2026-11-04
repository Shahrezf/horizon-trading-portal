import Image from "next/image";
import { cn } from "@/lib/utils";

/** Coin logo from CoinGecko, or the ticker's first letters when there is none (mock data). */
export function CoinIcon({
  symbol,
  imageUrl,
  size = 32,
  className,
}: {
  symbol: string;
  imageUrl?: string | null;
  size?: number;
  className?: string;
}) {
  if (imageUrl) {
    return (
      <Image
        src={imageUrl}
        alt=""
        width={size}
        height={size}
        className={cn("shrink-0 rounded-full", className)}
      />
    );
  }
  return (
    <span
      aria-hidden
      style={{ width: size, height: size }}
      className={cn(
        "inline-flex shrink-0 items-center justify-center rounded-full bg-accent text-[0.65rem] font-semibold text-accent-foreground",
        className,
      )}
    >
      {symbol.slice(0, 3)}
    </span>
  );
}
