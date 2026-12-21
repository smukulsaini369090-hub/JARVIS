import { ImageResponse } from "next/og";
import { MAX_PALETTE } from "@/lib/tokens";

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
          padding: "68px",
          backgroundColor: MAX_PALETTE.obsidian950,
          backgroundImage: `radial-gradient(circle at 18% 12%, ${MAX_PALETTE.cobalt900}, transparent 52%), radial-gradient(circle at 86% 84%, ${MAX_PALETTE.emerald900}, transparent 48%)`,
          color: MAX_PALETTE.slate50,
          fontFamily: "sans-serif",
        }}
      >
        <div
          style={{
            display: "flex",
            alignItems: "center",
            gap: "18px",
          }}
        >
          <div
            style={{
              width: "52px",
              height: "52px",
              borderRadius: "14px",
              backgroundColor: MAX_PALETTE.obsidian900,
              border: `2px solid ${MAX_PALETTE.cobalt400}`,
              display: "flex",
              alignItems: "center",
              justifyContent: "center",
              position: "relative",
            }}
          >
            <div
              style={{
                width: "26px",
                height: "26px",
                borderRadius: "9999px",
                border: `3px solid ${MAX_PALETTE.auroraBlue}`,
                display: "flex",
                alignItems: "center",
                justifyContent: "center",
              }}
            >
              <div
                style={{
                  width: "10px",
                  height: "10px",
                  borderRadius: "9999px",
                  backgroundColor: MAX_PALETTE.cobalt400,
                }}
              />
            </div>
          </div>
          <span
            style={{
              fontSize: 28,
              fontWeight: 600,
              letterSpacing: "-0.02em",
              color: MAX_PALETTE.slate50,
            }}
          >
            MAX AI / JARVIS
          </span>
        </div>

        <div style={{ display: "flex", flexDirection: "column", gap: "18px" }}>
          <span
            style={{
              fontSize: 64,
              fontWeight: 600,
              letterSpacing: "-0.03em",
              lineHeight: 1.08,
            }}
          >
            Official Android APK Portal
          </span>
          <span
            style={{
              fontSize: 27,
              color: MAX_PALETTE.slate300,
              maxWidth: "900px",
              lineHeight: 1.38,
            }}
          >
            Offline Vosk voice, on-demand local models, encrypted SQLCipher
            history, and permanently signed arm64-v8a / armeabi-v7a builds.
          </span>
        </div>

        <div
          style={{
            display: "flex",
            alignItems: "center",
            justifyContent: "space-between",
            borderTop: `1px solid ${MAX_PALETTE.obsidian750}`,
            paddingTop: "24px",
            fontSize: 22,
            color: MAX_PALETTE.cobalt400,
          }}
        >
          <span>Android 10+ (API 29-37) • 16KB Aligned • BYOK Gemini</span>
          <span style={{ color: MAX_PALETTE.emerald400 }}>
            Verified GitHub Releases
          </span>
        </div>
      </div>
    ),
    {
      ...size,
    }
  );
}
