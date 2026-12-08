import assert from "node:assert/strict";
import test from "node:test";
import {
  GITHUB_REPO_URL,
  SNAPSHOT_RELEASES,
  formatMib,
  formatReleaseDate,
  isAllowedGitHubReleaseUrl,
  parseGitHubReleasesPayload,
} from "../releases.ts";

test("isAllowedGitHubReleaseUrl permits only JARVIS release tags and download assets", () => {
  assert.equal(
    isAllowedGitHubReleaseUrl(
      `${GITHUB_REPO_URL}/releases/download/v1.0.4/JARVIS-v1.0.4-arm64-v8a-release.apk`
    ),
    true
  );
  assert.equal(
    isAllowedGitHubReleaseUrl(`${GITHUB_REPO_URL}/releases/tag/v1.0.4`),
    true
  );
  assert.equal(isAllowedGitHubReleaseUrl("https://evil.example/app.apk"), false);
  assert.equal(isAllowedGitHubReleaseUrl("javascript:alert(1)"), false);
  assert.equal(isAllowedGitHubReleaseUrl(null), false);
});

test("parseGitHubReleasesPayload extracts digests, skips drafts, and sorts APK variants", () => {
  const payload = [
    {
      tag_name: "v9.9.9-draft",
      draft: true,
      html_url: `${GITHUB_REPO_URL}/releases/tag/v9.9.9-draft`,
      assets: [
        {
          name: "JARVIS-v9.9.9-arm64-v8a-release.apk",
          size: 1000,
          browser_download_url: `${GITHUB_REPO_URL}/releases/download/v9.9.9/JARVIS-v9.9.9-arm64-v8a-release.apk`,
        },
      ],
    },
    {
      tag_name: "v1.0.5",
      name: "MAX AI / JARVIS v1.0.5",
      draft: false,
      prerelease: false,
      published_at: "2026-12-08T12:00:00Z",
      html_url: `${GITHUB_REPO_URL}/releases/tag/v1.0.5`,
      body: [
        "## MAX AI / JARVIS v1.0.5",
        "",
        "### What's Fixed & Improved",
        "- feat: instant QR handoff and release revalidation",
        "",
        "---",
        "- **`JARVIS-v1.0.5-armeabi-v7a-release.apk`**:",
        "  - SHA-256: `aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa`",
      ].join("\n"),
      assets: [
        {
          name: "JARVIS-v1.0.5-arm64-v8a-debug.apk",
          size: 254000000,
          digest:
            "sha256:bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb",
          browser_download_url: `${GITHUB_REPO_URL}/releases/download/v1.0.5/JARVIS-v1.0.5-arm64-v8a-debug.apk`,
        },
        {
          name: "JARVIS-v1.0.5-armeabi-v7a-release.apk",
          size: 135000000,
          browser_download_url: `${GITHUB_REPO_URL}/releases/download/v1.0.5/JARVIS-v1.0.5-armeabi-v7a-release.apk`,
        },
        {
          name: "JARVIS-v1.0.5-arm64-v8a-release.apk",
          size: 165000000,
          digest:
            "sha256:cccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccc",
          browser_download_url: `${GITHUB_REPO_URL}/releases/download/v1.0.5/JARVIS-v1.0.5-arm64-v8a-release.apk`,
        },
        {
          name: "SHA256SUMS.txt",
          size: 306,
          browser_download_url: `${GITHUB_REPO_URL}/releases/download/v1.0.5/SHA256SUMS.txt`,
        },
        {
          name: "JARVIS-v1.0.5-arm64-v8a-release.apk",
          size: 999,
          browser_download_url: "https://untrusted.example/spoof.apk",
        },
      ],
    },
  ];

  const releases = parseGitHubReleasesPayload(payload);
  assert.equal(releases.length, 1);
  const rel = releases[0];
  assert.equal(rel.tagName, "v1.0.5");
  assert.equal(rel.isLatest, true);
  assert.deepEqual(rel.highlights, ["feat: instant QR handoff and release revalidation"]);
  assert.equal(
    rel.checksumFileUrl,
    `${GITHUB_REPO_URL}/releases/download/v1.0.5/SHA256SUMS.txt`
  );
  assert.deepEqual(
    rel.apks.map((apk) => apk.id),
    ["arm64-v8a-release", "armeabi-v7a-release", "arm64-v8a-debug"]
  );
  assert.equal(
    rel.apks[0].sha256,
    "cccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccc"
  );
  assert.equal(
    rel.apks[1].sha256,
    "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
  );
});

test("format helpers format snapshot MiB and UTC release dates predictably", () => {
  assert.equal(formatMib(SNAPSHOT_RELEASES[0].apks[0].sizeBytes), "157.7 MiB");
  assert.equal(formatMib(0), "Unknown size");
  assert.equal(formatReleaseDate("2026-12-06T19:58:16Z"), "Dec 6, 2026");
  assert.equal(formatReleaseDate("invalid"), "Recent release");
});
