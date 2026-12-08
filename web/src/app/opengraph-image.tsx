import { ImageResponse } from "next/og";

export const alt = "MAX AI / JARVIS Android APK Portal";
export const size = {
  width: 1200,
  height: 630,
};
export const contentType = "image/png";

export default function Image() {
  return new ImageResponse(
    (
      <div
        style={{
          width: "100%",
          height: "100%",
          display: "flex",
          flexDirection: "column",
          justifyContent: "space-between",
          padding: "64px",
          backgroundColor: "#05070b",
          backgroundImage:
            "radial-gradient(circle at 15% 15%, rgba(79, 139, 255, 0.24), transparent 52%), radial-gradient(circle at 85% 80%, rgba(52, 211, 153, 0.14), transparent 50%)",
          color: "#f2f4f8",
          fontFamily: "sans-serif",
        }}
      >
        <div
          style={{
            display: "flex",
            alignItems: "center",
            gap: "16px",
          }}
        >
          <div
            style={{
              width: "44px",
              height: "44px",
              borderRadius: "12px",
              backgroundColor: "#111827",
              border: "2px solid #4f8bff",
              display: "flex",
              alignItems: "center",
              justifyContent: "center",
            }}
          >
            <div
              style={{
                width: "14px",
                height: "14px",
                borderRadius: "9999px",
                backgroundColor: "#4f8bff",
              }}
            />
          </div>
          <span style={{ fontSize: 28, fontWeight: 700, letterSpacing: "-0.02em" }}>
            MAX AI / JARVIS
          </span>
        </div>

        <div style={{ display: "flex", flexDirection: "column", gap: "18px" }}>
          <span
            style={{
              fontSize: 64,
              fontWeight: 700,
              letterSpacing: "-0.03em",
              lineHeight: 1.08,
            }}
          >
            Official Android APK Portal
          </span>
          <span
            style={{
              fontSize: 28,
              color: "#9ba7bc",
              maxWidth: "880px",
              lineHeight: 1.35,
            }}
          >
            Offline Vosk voice, MediaPipe &amp; LiteRT inference, SQLCipher storage,
            and permanently signed arm64-v8a / armeabi-v7a builds.
          </span>
        </div>

        <div
          style={{
            display: "flex",
            alignItems: "center",
            justifyContent: "space-between",
            borderTop: "1px solid rgba(255, 255, 255, 0.12)",
            paddingTop: "24px",
            fontSize: 22,
            color: "#78a8ff",
          }}
        >
          <span>Android 10+ (API 29-37) • 16KB Aligned • BYOK Gemini</span>
          <span style={{ color: "#34d399" }}>Verified GitHub Releases</span>
        </div>
      </div>
    ),
    {
      ...size,
    }
  );
}
