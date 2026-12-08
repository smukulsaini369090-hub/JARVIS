import assert from "node:assert/strict";
import test from "node:test";
import { buildQrSvgPath, encodeQrMatrix } from "../qr.ts";

function assertFinderAt(modules: boolean[][], top: number, left: number) {
  for (let dr = 0; dr < 7; dr++) {
    for (let dc = 0; dc < 7; dc++) {
      const border = dr === 0 || dr === 6 || dc === 0 || dc === 6;
      const center = dr >= 2 && dr <= 4 && dc >= 2 && dc <= 4;
      assert.equal(
        modules[top + dr][left + dc],
        border || center,
        `Finder mismatch at (${top + dr}, ${left + dc})`
      );
    }
  }
}

test("encodeQrMatrix creates valid finder, timing, and dark-module structure for portal & APK URLs", () => {
  const portalUrl = "https://jarvis-maxai.vercel.app/#downloads";
  const portalQr = encodeQrMatrix(portalUrl);
  assert.equal(portalQr.version, 3);
  assert.equal(portalQr.size, 29);
  assertFinderAt(portalQr.modules, 0, 0);
  assertFinderAt(portalQr.modules, 0, portalQr.size - 7);
  assertFinderAt(portalQr.modules, portalQr.size - 7, 0);
  assert.equal(portalQr.modules[portalQr.size - 8][8], true);

  for (let i = 8; i < portalQr.size - 8; i++) {
    assert.equal(portalQr.modules[6][i], i % 2 === 0);
    assert.equal(portalQr.modules[i][6], i % 2 === 0);
  }

  const apkUrl =
    "https://github.com/smukulsaini369090-hub/JARVIS/releases/download/v1.0.4/JARVIS-v1.0.4-arm64-v8a-release.apk";
  const apkQr = encodeQrMatrix(apkUrl);
  assert.equal(apkQr.version, 6);
  assert.equal(apkQr.size, 41);
  assertFinderAt(apkQr.modules, 0, 0);
  assertFinderAt(apkQr.modules, 0, apkQr.size - 7);
  assertFinderAt(apkQr.modules, apkQr.size - 7, 0);
  assert.equal(apkQr.modules[apkQr.size - 8][8], true);

  const svgPath = buildQrSvgPath(apkQr);
  assert.ok(svgPath.startsWith("M"));
  assert.ok(svgPath.includes("h7v1h-7z"));
});

test("encodeQrMatrix supports Versions 7..10 and rejects oversized strings", () => {
  const longUrl = `https://example.com/${"a".repeat(120)}`;
  const qr = encodeQrMatrix(longUrl);
  assert.ok(qr.version >= 7 && qr.version <= 10);
  assert.equal(qr.size, qr.version * 4 + 17);

  assert.throws(() => encodeQrMatrix("x".repeat(300)), /exceeds supported QR/);
});
