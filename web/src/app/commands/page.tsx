import type { Metadata } from "next";
import Link from "next/link";
import { ArrowRight, BookOpen } from "lucide-react";
import { CommandDirectory } from "@/components/CommandDirectory";
import { SiteFooter } from "@/components/SiteFooter";
import { SiteHeader } from "@/components/SiteHeader";
import { fetchReleasesFeed } from "@/lib/releases";

export const revalidate = 300;

export const metadata: Metadata = {
  title: "Voice & Chat Commands Directory — MAX AI / JARVIS",
  description:
    "Browse built-in Android voice and chat commands in MAX AI / JARVIS, including non-Accessibility actions and optional hands-free UI controls.",
};

export default async function CommandsPage() {
  const feed = await fetchReleasesFeed();

  return (
    <div id="top" className="flex min-h-screen flex-col overflow-x-clip">
      <a href="#main-content" className="skip-link">
        Skip to main content
      </a>
      <SiteHeader latestTag={feed.latest.tagName} currentPath="/commands" />

      <main id="main-content" className="mx-auto w-full max-w-6xl flex-1 px-4 py-10 sm:px-6 sm:py-14">
        <div className="flex flex-col justify-between gap-4 border-b border-[var(--border-subtle)] pb-8 md:flex-row md:items-end">
          <div className="max-w-2xl">
            <p className="font-mono text-xs font-medium uppercase tracking-wider text-[var(--text-muted)]">
              Synced with Android Command Library
            </p>
            <h1 className="mt-2 text-3xl font-semibold tracking-tight text-[var(--text-primary)] sm:text-4xl">
              Voice &amp; Chat Command Reference
            </h1>
            <p className="mt-3 text-base leading-relaxed text-[var(--text-muted)]">
              Core Chat, Gemini Q&amp;A, device hardware toggles, and deep-link launches work right away without Accessibility. Optional Accessibility unlocks cross-app taps and on-demand screen summaries.
            </p>
          </div>

          <Link
            href="/guides"
            className="btn-tactile touch-target inline-flex shrink-0 items-center gap-2 rounded-xl border border-[var(--btn-secondary-border)] bg-[var(--btn-secondary-bg)] px-4 py-2.5 text-sm font-medium text-[var(--text-primary)] hover:bg-[var(--btn-secondary-bg-hover)]"
          >
            <BookOpen className="h-4 w-4 text-[var(--accent-link)]" aria-hidden="true" />
            <span>OEM &amp; Restricted Settings Guides</span>
            <ArrowRight className="h-4 w-4" aria-hidden="true" />
          </Link>
        </div>

        <div className="mt-8">
          <CommandDirectory />
        </div>
      </main>

      <SiteFooter
        latestTag={feed.latest.tagName}
        latestHtmlUrl={feed.latest.htmlUrl}
      />
    </div>
  );
}
