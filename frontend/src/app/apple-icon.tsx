import { ImageResponse } from "next/og";

// Home-screen icon for iOS: the Horizon mark (same drawing as icon.svg) on a full square,
// because iOS rounds the corners itself.
export const size = { width: 180, height: 180 };
export const contentType = "image/png";

export default function AppleIcon() {
  return new ImageResponse(
    <div
      style={{
        width: "100%",
        height: "100%",
        display: "flex",
        background: "#2a5bd7",
      }}
    >
      <svg width="180" height="180" viewBox="0 0 32 32">
        <path
          d="M9 20a7 7 0 0 1 14 0"
          fill="none"
          stroke="#fbfcfe"
          strokeWidth="2.4"
          strokeLinecap="round"
        />
        <path
          d="M6.5 23.5h19"
          stroke="#fbfcfe"
          strokeWidth="2.4"
          strokeLinecap="round"
        />
        <path
          d="M16 9.5v2.6M9.6 12.2l1.7 1.7M22.4 12.2l-1.7 1.7"
          stroke="#fbfcfe"
          strokeWidth="2"
          strokeLinecap="round"
          opacity="0.75"
        />
      </svg>
    </div>,
    size,
  );
}
