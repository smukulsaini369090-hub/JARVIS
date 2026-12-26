export type ApkVariantId =
  | "arm64-v8a-release"
  | "armeabi-v7a-release"
  | "arm64-v8a-debug";

export interface ApkArtifact {
  id: ApkVariantId;
  name: string;
  label: string;
  shortLabel: string;
  archBadge: string;
  packageId: string;
  recommended: boolean;
  debuggable: boolean;
  description: string;
  sizeBytes: number;
  sizeLabel: string;
  sha256: string | null;
  downloadUrl: string;
}

export interface ReleaseSummary {
  tagName: string;
  name: string;
  publishedAt: string;
  htmlUrl: string;
  isLatest: boolean;
  checksumFileUrl: string | null;
  highlights: string[];
  apks: ApkArtifact[];
}

export interface PortalReleaseFeed {
  releases: ReleaseSummary[];
  latest: ReleaseSummary;
  source: "live" | "snapshot";
  syncedAtIso: string;
}

export const GITHUB_REPO_OWNER = "smukulsaini369090-hub";
export const GITHUB_REPO_NAME = "JARVIS";
export const GITHUB_REPO_URL = `https://github.com/${GITHUB_REPO_OWNER}/${GITHUB_REPO_NAME}`;
export const GITHUB_RELEASES_API = `https://api.github.com/repos/${GITHUB_REPO_OWNER}/${GITHUB_REPO_NAME}/releases?per_page=30`;
export const RELEASE_SIGNING_CERT_SHA256 =
  "65bd8241aaadea94aba32179e4d89892788ee5e3d0f794ea15e499b5686b983d";

const ALLOWED_ASSET_PREFIX = `${GITHUB_REPO_URL}/releases/download/`;
const ALLOWED_TAG_PREFIX = `${GITHUB_REPO_URL}/releases/tag/`;

export function isAllowedGitHubReleaseUrl(url: unknown): url is string {
  if (typeof url !== "string") return false;
  return (
    url.startsWith(ALLOWED_ASSET_PREFIX) || url.startsWith(ALLOWED_TAG_PREFIX)
  );
}

export function formatMib(bytes: number): string {
  if (!Number.isFinite(bytes) || bytes <= 0) return "Unknown size";
  const mib = bytes / (1024 * 1024);
  return `${mib.toFixed(1)} MiB`;
}

export function formatReleaseDate(iso: string): string {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return "Recent release";
  return new Intl.DateTimeFormat("en-US", {
    year: "numeric",
    month: "short",
    day: "numeric",
    timeZone: "UTC",
  }).format(date);
}

function classifyApkVariant(filename: string): ApkVariantId | null {
  if (filename.endsWith("arm64-v8a-release.apk")) return "arm64-v8a-release";
  if (filename.endsWith("armeabi-v7a-release.apk"))
    return "armeabi-v7a-release";
  if (filename.endsWith("arm64-v8a-debug.apk")) return "arm64-v8a-debug";
  return null;
}

function getVariantMetadata(variant: ApkVariantId) {
  switch (variant) {
    case "arm64-v8a-release":
      return {
        label: "64-bit ARM Release",
        shortLabel: "arm64-v8a Release",
        archBadge: "arm64-v8a",
        packageId: "com.maxai.assistant",
        recommended: true,
        debuggable: false,
        description:
          "Recommended for modern 64-bit Android phones. R8-optimized, 16KB page-aligned, BYOK Gemini runtime.",
      };
    case "armeabi-v7a-release":
      return {
        label: "32-bit ARM Release",
        shortLabel: "armeabi-v7a Release",
        archBadge: "armeabi-v7a",
        packageId: "com.maxai.assistant",
        recommended: false,
        debuggable: false,
        description:
          "Compact 32-bit ARM build for older phones and tablets. Same permanent release signature.",
      };
    case "arm64-v8a-debug":
      return {
        label: "64-bit ARM Debug",
        shortLabel: "arm64-v8a Debug",
        archBadge: "arm64-v8a",
        packageId: "com.maxai.assistant.debug",
        recommended: false,
        debuggable: true,
        description:
          "Debuggable diagnostics package with zero R8 stripping risk. Installs alongside Release builds.",
      };
  }
}

function extractBodyShaMap(body: string): Map<string, string> {
  const map = new Map<string, string>();
  const lines = body.split(/\r?\n/);
  let currentFile: string | null = null;

  for (const rawLine of lines) {
    const fileMatch = rawLine.match(/`(JARVIS-[^`]+\.apk)`/);
    if (fileMatch) {
      currentFile = fileMatch[1];
    }
    const shaMatch = rawLine.match(/SHA-256:\s*`?([a-fA-F0-9]{64})`?/);
    if (shaMatch && currentFile) {
      map.set(currentFile, shaMatch[1].toLowerCase());
      currentFile = null;
    }
  }
  return map;
}

function extractHighlights(body: string): string[] {
  const lines = body.split(/\r?\n/);
  const items: string[] = [];
  let inChangesSection = false;

  for (const rawLine of lines) {
    const trimmed = rawLine.trim();
    if (/^###\s+What'?s Fixed/i.test(trimmed)) {
      inChangesSection = true;
      continue;
    }
    if (inChangesSection && (trimmed.startsWith("---") || /^###\s+/.test(trimmed))) {
      break;
    }
    if (inChangesSection && trimmed.startsWith("- ")) {
      items.push(trimmed.slice(2).trim());
    }
  }

  if (items.length > 0) return items.slice(0, 8);

  return lines
    .map((line) => line.trim())
    .filter((line) => line.startsWith("- ") && !line.includes("SHA-256:"))
    .map((line) => line.slice(2).trim())
    .slice(0, 6);
}

interface RawGitHubAsset {
  name?: unknown;
  size?: unknown;
  digest?: unknown;
  browser_download_url?: unknown;
}

interface RawGitHubRelease {
  tag_name?: unknown;
  name?: unknown;
  draft?: unknown;
  prerelease?: unknown;
  published_at?: unknown;
  html_url?: unknown;
  body?: unknown;
  assets?: unknown;
}

export function parseGitHubReleasesPayload(payload: unknown): ReleaseSummary[] {
  if (!Array.isArray(payload)) return [];

  const parsed: ReleaseSummary[] = [];

  for (const entry of payload as RawGitHubRelease[]) {
    if (!entry || typeof entry !== "object") continue;
    if (entry.draft === true) continue;

    const tagName = typeof entry.tag_name === "string" ? entry.tag_name.trim() : "";
    const htmlUrl = typeof entry.html_url === "string" ? entry.html_url : "";
    if (!tagName || !isAllowedGitHubReleaseUrl(htmlUrl)) continue;

    const body = typeof entry.body === "string" ? entry.body : "";
    const bodyShaMap = extractBodyShaMap(body);
    const rawAssets = Array.isArray(entry.assets)
      ? (entry.assets as RawGitHubAsset[])
      : [];

    let checksumFileUrl: string | null = null;
    const apks: ApkArtifact[] = [];

    for (const asset of rawAssets) {
      if (!asset || typeof asset !== "object") continue;
      const assetName = typeof asset.name === "string" ? asset.name : "";
      const downloadUrl =
        typeof asset.browser_download_url === "string"
          ? asset.browser_download_url
          : "";

      if (!assetName || !isAllowedGitHubReleaseUrl(downloadUrl)) continue;

      if (assetName === "SHA256SUMS.txt") {
        checksumFileUrl = downloadUrl;
        continue;
      }

      const variantId = classifyApkVariant(assetName);
      if (!variantId) continue;

      const rawDigest =
        typeof asset.digest === "string" && asset.digest.startsWith("sha256:")
          ? asset.digest.slice(7).toLowerCase()
          : null;
      const sha256 = rawDigest ?? bodyShaMap.get(assetName) ?? null;
      const sizeBytes = typeof asset.size === "number" ? asset.size : 0;
      const meta = getVariantMetadata(variantId);

      apks.push({
        id: variantId,
        name: assetName,
        label: meta.label,
        shortLabel: meta.shortLabel,
        archBadge: meta.archBadge,
        packageId: meta.packageId,
        recommended: meta.recommended,
        debuggable: meta.debuggable,
        description: meta.description,
        sizeBytes,
        sizeLabel: formatMib(sizeBytes),
        sha256,
        downloadUrl,
      });
    }

    if (apks.length === 0) continue;

    const order: Record<ApkVariantId, number> = {
      "arm64-v8a-release": 0,
      "armeabi-v7a-release": 1,
      "arm64-v8a-debug": 2,
    };
    apks.sort((a, b) => order[a.id] - order[b.id]);

    parsed.push({
      tagName,
      name:
        typeof entry.name === "string" && entry.name.trim()
          ? entry.name.trim()
          : `MAX AI / JARVIS ${tagName}`,
      publishedAt:
        typeof entry.published_at === "string" ? entry.published_at : "",
      htmlUrl,
      isLatest: parsed.length === 0 && entry.prerelease !== true,
      checksumFileUrl,
      highlights: extractHighlights(body),
      apks,
    });
  }

  return parsed;
}

export const SNAPSHOT_RELEASES: ReleaseSummary[] = [
  {
    tagName: "v1.1.1",
    name: "MAX AI / JARVIS v1.1.1",
    publishedAt: "2026-12-22T10:49:19Z",
    htmlUrl: `${GITHUB_REPO_URL}/releases/tag/v1.1.1`,
    isLatest: true,
    checksumFileUrl: `${GITHUB_REPO_URL}/releases/download/v1.1.1/SHA256SUMS.txt`,
    highlights: [
      "feat(auth): dual-theme JarvisAuthScreen (Obsidian OLED & Porcelain Light) wired to real SQLCipher & BiometricPrompt",
      "fix(ai): hardened 6-tier failover, offline short-circuit, circuit breakers, and local LLM safety",
      "feat(ui): Apple iOS Liquid Glass & HIG redesign across Android and Next.js portal",
    ],
    apks: [
      {
        id: "arm64-v8a-release",
        name: "JARVIS-v1.1.1-arm64-v8a-release.apk",
        ...getVariantMetadata("arm64-v8a-release"),
        sizeBytes: 117317111,
        sizeLabel: formatMib(117317111),
        sha256:
          "220b671f852c806812ef329ce1e65f21ebc9b4ce011a0f3878416cce14cabecd",
        downloadUrl: `${GITHUB_REPO_URL}/releases/download/v1.1.1/JARVIS-v1.1.1-arm64-v8a-release.apk`,
      },
      {
        id: "armeabi-v7a-release",
        name: "JARVIS-v1.1.1-armeabi-v7a-release.apk",
        ...getVariantMetadata("armeabi-v7a-release"),
        sizeBytes: 98221583,
        sizeLabel: formatMib(98221583),
        sha256:
          "bf6c8c28a7ee1778a9ed7a5a1c950763d3ca11306f580cf9beeaaa00645ae6f3",
        downloadUrl: `${GITHUB_REPO_URL}/releases/download/v1.1.1/JARVIS-v1.1.1-armeabi-v7a-release.apk`,
      },
      {
        id: "arm64-v8a-debug",
        name: "JARVIS-v1.1.1-arm64-v8a-debug.apk",
        ...getVariantMetadata("arm64-v8a-debug"),
        sizeBytes: 205815326,
        sizeLabel: formatMib(205815326),
        sha256:
          "33f1f2423abe02925ecada9de8a5b1f4fc6fbc67291665d9c9b7a4e7f0bf29bb",
        downloadUrl: `${GITHUB_REPO_URL}/releases/download/v1.1.1/JARVIS-v1.1.1-arm64-v8a-debug.apk`,
      },
    ],
  },
  {
    tagName: "v1.1.0",
    name: "MAX AI / JARVIS v1.1.0",
    publishedAt: "2026-12-21T18:44:24Z",
    htmlUrl: `${GITHUB_REPO_URL}/releases/tag/v1.1.0`,
    isLatest: false,
    checksumFileUrl: `${GITHUB_REPO_URL}/releases/download/v1.1.0/SHA256SUMS.txt`,
    highlights: [
      "Apple iOS Liquid Glass & HIG UI redesign across Android and Next.js portal.",
      "6-Tier AI Failover with circuit breakers, PII-masked SSE/JSON fallback, and SHA-256 verified local model catalog.",
    ],
    apks: [
      {
        id: "arm64-v8a-release",
        name: "JARVIS-v1.1.0-arm64-v8a-release.apk",
        ...getVariantMetadata("arm64-v8a-release"),
        sizeBytes: 117300727,
        sizeLabel: formatMib(117300727),
        sha256:
          "bd22b61863c4193ae489ad77507e22359547bc6be82f22fdd03548dcdae9987e",
        downloadUrl: `${GITHUB_REPO_URL}/releases/download/v1.1.0/JARVIS-v1.1.0-arm64-v8a-release.apk`,
      },
    ],
  },
];

export async function fetchReleasesFeed(): Promise<PortalReleaseFeed> {
  const headers: HeadersInit = {
    Accept: "application/vnd.github+json",
    "User-Agent": "jarvis-maxai-portal",
  };
  if (process.env.GITHUB_TOKEN) {
    headers.Authorization = `Bearer ${process.env.GITHUB_TOKEN}`;
  }

  try {
    const response = await fetch(GITHUB_RELEASES_API, {
      headers,
      signal: AbortSignal.timeout(6000),
      next: { revalidate: 300 },
    });

    if (response.ok) {
      const payload = (await response.json()) as unknown;
      const releases = parseGitHubReleasesPayload(payload);
      if (releases.length > 0) {
        return {
          releases,
          latest: releases[0],
          source: "live",
          syncedAtIso: new Date().toISOString(),
        };
      }
    }
  } catch {
    // Graceful snapshot fallback keeps download portal available even under offline or GitHub API throttling
  }

  return {
    releases: SNAPSHOT_RELEASES,
    latest: SNAPSHOT_RELEASES[0],
    source: "snapshot",
    syncedAtIso: SNAPSHOT_RELEASES[0].publishedAt,
  };
}
