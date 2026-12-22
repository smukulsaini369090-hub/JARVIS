import assert from "node:assert/strict";
import test from "node:test";
import { SNAPSHOT_RELEASES } from "../releases.ts";
import {
  buildPortalMarkdown,
  prefersMarkdown,
  sanitizeMarkdownPath,
} from "../portal-markdown.ts";

test("prefersMarkdown honors RFC Accept q-values and preserves browser text/html defaults", () => {
  assert.equal(prefersMarkdown("text/markdown"), true);
  assert.equal(prefersMarkdown("text/markdown, text/html;q=0.8"), true);
  assert.equal(
    prefersMarkdown("text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"),
    false
  );
  assert.equal(prefersMarkdown("text/html, text/markdown;q=0.5"), false);
  assert.equal(prefersMarkdown(null), false);
});

test("buildPortalMarkdown emits canonical APK links, checksums, and agent guidance", () => {
  const md = buildPortalMarkdown(
    {
      releases: SNAPSHOT_RELEASES,
      latest: SNAPSHOT_RELEASES[0],
      source: "snapshot",
      syncedAtIso: SNAPSHOT_RELEASES[0].publishedAt,
    },
    "https://jarvis-maxai.vercel.app"
  );

  assert.match(md, /## When to use this portal/);
  assert.match(md, /JARVIS-v1\.1\.1-arm64-v8a-release\.apk/);
  assert.match(md, /SHA256SUMS\.txt/);
  assert.match(md, /65bd8241aaadea94aba32179e4d89892788ee5e3d0f794ea15e499b5686b983d/);
  assert.match(md, /https:\/\/jarvis-maxai\.vercel\.app\/commands/);
  assert.match(md, /https:\/\/jarvis-maxai\.vercel\.app\/guides/);
});

test("sanitizeMarkdownPath strips backticks, CR, LF, and control characters", () => {
  const dirty = "/bad`path\r\n# Injected\u0000Heading";
  const cleaned = sanitizeMarkdownPath(dirty);
  assert.equal(cleaned.includes("`"), false);
  assert.equal(cleaned.includes("\r"), false);
  assert.equal(cleaned.includes("\n"), false);
  assert.equal(cleaned.includes("\u0000"), false);
  assert.equal(cleaned, "/badpath# InjectedHeading");
});
