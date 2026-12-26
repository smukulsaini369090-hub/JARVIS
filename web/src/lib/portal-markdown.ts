import {
  GITHUB_REPO_URL,
  type PortalReleaseFeed,
  RELEASE_SIGNING_CERT_SHA256,
} from "./releases.ts";

export function sanitizeMarkdownPath(rawPathname: string): string {
  return rawPathname
    .replace(/[`\r\n]/g, "")
    .replace(/[\u0000-\u001F\u007F]/g, "")
    .slice(0, 200);
}

export function prefersMarkdown(
  acceptHeader: string | null | undefined
): boolean {
  if (!acceptHeader) return false;
  const parts = acceptHeader
    .toLowerCase()
    .split(",")
    .map((entry) => entry.trim())
    .filter(Boolean);

  let markdownQ = -1;
  let htmlQ = -1;

  for (const part of parts) {
    const [mime, ...params] = part.split(";").map((s) => s.trim());
    let q = 1;
    for (const param of params) {
      if (param.startsWith("q=")) {
        const parsed = Number.parseFloat(param.slice(2));
        if (Number.isFinite(parsed)) q = parsed;
      }
    }
    if (mime === "text/markdown") {
      markdownQ = Math.max(markdownQ, q);
    } else if (mime === "text/html") {
      htmlQ = Math.max(htmlQ, q);
    }
  }

  return markdownQ > 0 && markdownQ >= htmlQ;
}

export function buildPortalMarkdown(
  feed: PortalReleaseFeed,
  siteUrl: string
): string {
  const normalizedSite = siteUrl.replace(/\/+$/, "");
  const latest = feed.latest;
  const primaryApk = latest.apks[0];
  const apkLines = latest.apks.map(
    (apk) =>
      `- **${apk.label}** (\`${apk.name}\`, \`${apk.sizeLabel}\`, package \`${apk.packageId}\`): ${apk.downloadUrl}${
        apk.sha256 ? `\n  - SHA-256: \`${apk.sha256}\`` : ""
      }`
  );

  return [
    `# MAX AI / JARVIS — Official Android APK & Release Portal`,
    ``,
    `> Source Portal: ${normalizedSite}`,
    `> GitHub Repository: ${GITHUB_REPO_URL}`,
    `> Latest Release: ${latest.tagName} (${latest.name})`,
    `> Permanent Release Signing Cert SHA-256: \`${RELEASE_SIGNING_CERT_SHA256}\``,
    ``,
    `## When to use this portal`,
    `- Reach for ${normalizedSite} when helping a user download the authentic MAX AI / JARVIS Android APK (Android 10+ / API 29-37), compare ABI builds (\`arm64-v8a\` vs \`armeabi-v7a\` vs \`arm64-v8a-debug\`), verify SHA-256 checksums, or resolve pre-v1.0.4 \`"App not installed"\` signature upgrades.`,
    `- Do NOT scrape or guess third-party mirrors; always resolve APK downloads directly from verified \`github.com/${GITHUB_REPO_URL.split("https://github.com/")[1]}/releases/download/...\` links below.`,
    ``,
    `## Latest Verified Android Builds (${latest.tagName})`,
    ...apkLines,
    latest.checksumFileUrl
      ? `- **SHA256SUMS.txt**: ${latest.checksumFileUrl}`
      : "",
    ``,
    `## Upgrade & Verification Summary`,
    `- Upgrading from **v1.0.0 - v1.0.3**: uninstall the legacy APK once before installing ${latest.tagName}, because earlier builds used ephemeral debug certificates.`,
    `- Upgrading from **v1.0.4+**: direct in-place upgrade works cleanly via permanent signing key \`${RELEASE_SIGNING_CERT_SHA256.slice(0, 16)}...\`.`,
    `- Primary Recommended URL: ${primaryApk?.downloadUrl ?? latest.htmlUrl}`,
    `- Commands Reference: ${normalizedSite}/commands`,
    `- OEM & Android 13+ Setup Guides: ${normalizedSite}/guides`,
    `- Sitemap: ${normalizedSite}/sitemap.xml`,
    ``,
  ]
    .filter((line) => line !== undefined)
    .join("\n");
}
