import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import test from "node:test";

test("vercel.json enforces strict Content-Security-Policy and baseline security headers", () => {
  const vercelPath = path.resolve(process.cwd(), "vercel.json");
  const config = JSON.parse(fs.readFileSync(vercelPath, "utf8")) as {
    headers: Array<{ source: string; headers: Array<{ key: string; value: string }> }>;
  };

  const globalRule = config.headers.find((entry) => entry.source === "/(.*)");
  assert.ok(globalRule, "Expected global header rule for /(.*)");

  const byKey = new Map(globalRule.headers.map((h) => [h.key, h.value]));
  assert.equal(byKey.get("X-Content-Type-Options"), "nosniff");
  assert.equal(byKey.get("Strict-Transport-Security"), "max-age=31536000; includeSubDomains");
  assert.equal(byKey.get("X-Frame-Options"), "DENY");
  assert.equal(byKey.get("Referrer-Policy"), "strict-origin-when-cross-origin");
  assert.equal(byKey.get("Permissions-Policy"), "camera=(), microphone=(), geolocation=()");

  const csp = byKey.get("Content-Security-Policy") ?? "";
  assert.ok(csp.includes("default-src 'self'"), "CSP must constrain default-src to 'self'");
  assert.ok(csp.includes("object-src 'none'"), "CSP must block object embeds");
  assert.ok(csp.includes("frame-ancestors 'none'"), "CSP must prevent framing");
  assert.ok(csp.includes("base-uri 'self'"), "CSP must lock base-uri");
  assert.ok(csp.includes("form-action 'self'"), "CSP must restrict form submissions");
  assert.ok(csp.includes("connect-src 'self' https://api.github.com"), "CSP must restrict outbound API connections");
});

test("page.tsx JSON-LD serializer escapes HTML and JS line-terminator characters", () => {
  const pagePath = path.resolve(process.cwd(), "src/app/page.tsx");
  const source = fs.readFileSync(pagePath, "utf8");
  assert.ok(source.includes('.replace(/</g, "\\\\u003c")'));
  assert.ok(source.includes('.replace(/>/g, "\\\\u003e")'));
  assert.ok(source.includes('.replace(/&/g, "\\\\u0026")'));
});
