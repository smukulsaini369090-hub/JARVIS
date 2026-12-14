import Link from "next/link";
import { ArrowUpRight, ShieldCheck } from "lucide-react";
import { CapabilitiesGrid } from "@/components/CapabilitiesGrid";
import { JarvisMark } from "@/components/JarvisMark";
import { PortalReleaseSection } from "@/components/PortalReleaseSection";
import { SiteHeader } from "@/components/SiteHeader";
import {
  GITHUB_REPO_URL,
  RELEASE_SIGNING_CERT_SHA256,
  fetchReleasesFeed,
} from "@/lib/releases";

export const revalidate = 300;

const SITE_URL =
  process.env.NEXT_PUBLIC_SITE_URL ?? "https://jarvis-maxai.vercel.app";

export default async function HomePage() {
  const feed = await fetchReleasesFeed();
  const primaryApk = feed.latest.apks[0];

  const softwareJsonLd = {
    "@context": "https://schema.org",
    "@type": "SoftwareApplication",
    name: "MAX AI / JARVIS",
    operatingSystem: "Android 10+ (API 29-37)",
    applicationCategory: "UtilitiesApplication",
    softwareVersion: feed.latest.tagName,
    url: SITE_URL,
    downloadUrl: primaryApk?.downloadUrl ?? feed.latest.htmlUrl,
    sameAs: [GITHUB_REPO_URL],
    description:
      "Local-first Android AI voice assistant with offline Vosk wake-word listening, MediaPipe and LiteRT inference, SQLCipher local encryption, and Accessibility navigation.",
    author: {
      "@type": "Person",
      name: "Mukul Saini",
      url: "https://github.com/smukulsaini369090-hub",
    },
    offers: {
      "@type": "Offer",
      price: "0",
      priceCurrency: "USD",
    },
  };

  return (
    <div className="flex min-h-screen flex-col">
      <script
        type="application/ld+json"
        dangerouslySetInnerHTML={{
          __html: JSON.stringify(softwareJsonLd)
            .replace(/</g, "\\u003c")
            .replace(/>/g, "\\u003e")
            .replace(/&/g, "\\u0026")
            .replace(/\u2028/g, "\\u2028")
            .replace(/\u2029/g, "\\u2029"),
        }}
      />
      <a
        href="#downloads"
        className="sr-only focus:not-sr-only focus:fixed focus:left-4 focus:top-4 focus:z-50 focus:rounded-xl focus:bg-[var(--btn-primary-bg)] focus:px-4 focus:py-2.5 focus:text-sm focus:font-semibold focus:text-[var(--btn-primary-fg)]"
      >
        Skip to APK downloads
      </a>

      <SiteHeader latestTag={feed.latest.tagName} />

      <main className="flex-1">
        <PortalReleaseSection
          initialFeed={feed}
          capabilitiesSlot={<CapabilitiesGrid />}
        />
      </main>

      <footer className="border-t border-[var(--border-subtle)] bg-[var(--bg-surface)]">
        <div className="mx-auto flex max-w-6xl flex-col gap-4 px-4 py-8 text-xs text-[var(--text-muted)] sm:flex-row sm:items-center sm:justify-between sm:px-6">
          <div className="flex items-start gap-3 sm:items-center">
            <JarvisMark className="h-6 w-6 shrink-0" />
            <div>
              <p className="font-medium text-[var(--text-primary)]">
                MAX AI / JARVIS Android Distribution Portal
              </p>
              <p className="mt-0.5 flex items-center gap-1.5 font-mono text-xs text-[var(--text-muted)]">
                <ShieldCheck
                  className="h-3.5 w-3.5 shrink-0 text-[var(--status-verified)]"
                  aria-hidden="true"
                />
                <span>
                  Release Cert: {RELEASE_SIGNING_CERT_SHA256.slice(0, 16)}... •
                  Android 10+ (API 29-37)
                </span>
              </p>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-4">
            <Link
              href="/commands"
              className="interactive-link touch-target inline-flex items-center rounded-lg px-2 py-1 text-[var(--text-secondary)] hover:text-[var(--text-primary)]"
            >
              Commands
            </Link>
            <Link
              href="/guides"
              className="interactive-link touch-target inline-flex items-center rounded-lg px-2 py-1 text-[var(--text-secondary)] hover:text-[var(--text-primary)]"
            >
              Setup guides
            </Link>
            <a
              href={feed.latest.htmlUrl}
              target="_blank"
              rel="noopener noreferrer"
              className="interactive-link touch-target inline-flex items-center gap-1 rounded-lg px-2 py-1 text-[var(--text-secondary)] hover:text-[var(--text-primary)]"
            >
              <span>Latest release ({feed.latest.tagName})</span>
              <ArrowUpRight className="h-3.5 w-3.5" aria-hidden="true" />
            </a>
            <a
              href={GITHUB_REPO_URL}
              target="_blank"
              rel="noopener noreferrer"
              className="interactive-link touch-target inline-flex items-center gap-1 rounded-lg px-2 py-1 text-[var(--text-secondary)] hover:text-[var(--text-primary)]"
            >
              <span>Source repository</span>
              <ArrowUpRight className="h-3.5 w-3.5" aria-hidden="true" />
            </a>
          </div>
        </div>
      </footer>
    </div>
  );
}
