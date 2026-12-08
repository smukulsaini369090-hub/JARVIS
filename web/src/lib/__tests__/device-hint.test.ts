import assert from "node:assert/strict";
import test from "node:test";
import { detectDeviceGuidance } from "../device-hint.ts";

test("detectDeviceGuidance accurately detects Android 64-bit, Android 32-bit, iOS, and Desktop", () => {
  const android64 = detectDeviceGuidance({
    userAgent:
      "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36",
    architecture: "arm",
    bitness: "64",
    mobile: true,
  });
  assert.equal(android64.kind, "android-64");
  assert.equal(android64.suggestedVariant, "arm64-v8a-release");

  const android32 = detectDeviceGuidance({
    userAgent:
      "Mozilla/5.0 (Linux; Android 11; armv7l) AppleWebKit/537.36 Chrome/120.0.0.0 Mobile Safari/537.36",
    architecture: "arm",
    bitness: "32",
    mobile: true,
  });
  assert.equal(android32.kind, "android-32");
  assert.equal(android32.suggestedVariant, "armeabi-v7a-release");

  const androidGeneric = detectDeviceGuidance({
    userAgent:
      "Mozilla/5.0 (Linux; Android 14; SM-S928B) AppleWebKit/537.36 Chrome/130.0.0.0 Mobile Safari/537.36",
  });
  assert.equal(androidGeneric.kind, "android-generic");
  assert.equal(androidGeneric.suggestedVariant, "arm64-v8a-release");

  const ios = detectDeviceGuidance({
    userAgent:
      "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 Safari/604.1",
  });
  assert.equal(ios.kind, "ios");

  const desktop = detectDeviceGuidance({
    userAgent:
      "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36",
    architecture: "x86",
    bitness: "64",
    mobile: false,
  });
  assert.equal(desktop.kind, "desktop");
  assert.equal(desktop.suggestedVariant, "arm64-v8a-release");
});
