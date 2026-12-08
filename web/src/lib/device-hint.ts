import type { ApkVariantId } from "./releases.ts";

export interface DeviceSignalInput {
  userAgent: string;
  architecture?: string;
  bitness?: string;
  mobile?: boolean;
  maxTouchPoints?: number;
}

export interface DeviceGuidance {
  kind: "android-64" | "android-32" | "android-generic" | "ios" | "desktop";
  badge: string;
  detail: string;
  suggestedVariant: ApkVariantId;
}

interface NavigatorUADataLike {
  mobile?: boolean;
  getHighEntropyValues?: (
    hints: string[]
  ) => Promise<{ architecture?: string; bitness?: string; mobile?: boolean }>;
}

/**
 * Computes conservative, non-blocking APK guidance from browser platform hints.
 */
export function detectDeviceGuidance(input: DeviceSignalInput): DeviceGuidance {
  const ua = input.userAgent || "";
  const arch = (input.architecture || "").toLowerCase();
  const bitness = (input.bitness || "").trim();

  if (/iphone|ipad|ipod/i.test(ua) || (/macintosh/i.test(ua) && (input.maxTouchPoints ?? 0) > 1)) {
    return {
      kind: "ios",
      badge: "iPhone / iPad detected",
      detail: "MAX AI / JARVIS is an Android app (Android 10+). Open this link on your Android phone to install.",
      suggestedVariant: "arm64-v8a-release",
    };
  }

  if (/android/i.test(ua)) {
    if (
      (arch === "arm" && bitness === "32") ||
      /\b(armeabi|armv7l|armv7|arm32)\b/i.test(ua)
    ) {
      return {
        kind: "android-32",
        badge: "32-bit ARM Android detected",
        detail: "Select 32-bit ARM Release (armeabi-v7a) for compatible hardware, or test 64-bit if your OS supports it.",
        suggestedVariant: "armeabi-v7a-release",
      };
    }

    if (
      (arch === "arm" && bitness === "64") ||
      /\b(arm64|aarch64|armv8)\b/i.test(ua)
    ) {
      return {
        kind: "android-64",
        badge: "64-bit ARM Android detected",
        detail: "arm64-v8a Release matches this device for native 16KB page-aligned performance.",
        suggestedVariant: "arm64-v8a-release",
      };
    }

    return {
      kind: "android-generic",
      badge: "Android browser detected",
      detail: "arm64-v8a Release fits nearly all Android 10+ phones; armeabi-v7a stays ready for 32-bit devices.",
      suggestedVariant: "arm64-v8a-release",
    };
  }

  return {
    kind: "desktop",
    badge: "Browsing on desktop",
    detail: "Scan the phone QR inside the workbench or transfer arm64-v8a Release to your Android 10+ device.",
    suggestedVariant: "arm64-v8a-release",
  };
}

/**
 * Safely inspects browser navigator metadata on the client without throwing on restricted browsers.
 */
export async function readClientDeviceSignals(): Promise<DeviceSignalInput> {
  if (typeof navigator === "undefined") {
    return { userAgent: "" };
  }

  const base: DeviceSignalInput = {
    userAgent: navigator.userAgent || "",
    maxTouchPoints: navigator.maxTouchPoints || 0,
  };

  const uaData = (navigator as Navigator & { userAgentData?: NavigatorUADataLike })
    .userAgentData;
  if (uaData) {
    base.mobile = uaData.mobile;
    if (typeof uaData.getHighEntropyValues === "function") {
      try {
        const high = await uaData.getHighEntropyValues([
          "architecture",
          "bitness",
          "mobile",
        ]);
        base.architecture = high.architecture;
        base.bitness = high.bitness;
        if (typeof high.mobile === "boolean") {
          base.mobile = high.mobile;
        }
      } catch {
        // Browsers may restrict high-entropy hints; base userAgent still suffices
      }
    }
  }

  return base;
}
