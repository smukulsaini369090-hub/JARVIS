import { CapabilitiesGrid } from "@/components/CapabilitiesGrid";
import { PortalReleaseSection } from "@/components/PortalReleaseSection";
import { SiteFooter } from "@/components/SiteFooter";
import { SiteHeader } from "@/components/SiteHeader";
import {
  GITHUB_REPO_URL,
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
      "Local-first Android AI voice assistant with offline Vosk wake-word listening, 6-tier multi-key Gemini / PII-masked fallback / LiteRT local failover, SQLCipher local encryption, and optional Accessibility navigation.",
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
      <a href="#main-content" className="skip-link">
        Skip to main content
      </a>

      <SiteHeader latestTag={feed.latest.tagName} />

      <main id="main-content" className="flex-1">
        <PortalReleaseSection
          initialFeed={feed}
          capabilitiesSlot={<CapabilitiesGrid />}
        />
      </main>

      <SiteFooter
        latestTag={feed.latest.tagName}
        latestHtmlUrl={feed.latest.htmlUrl}
      />
    </div>
  );
}
