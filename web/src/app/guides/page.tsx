import type { Metadata } from "next";
import Link from "next/link";
import { ArrowRight, BatteryCharging, ShieldAlert, Smartphone } from "lucide-react";
import { SiteFooter } from "@/components/SiteFooter";
import { SiteHeader } from "@/components/SiteHeader";
import { OEM_GUIDES, RESTRICTED_SETTINGS_GUIDE } from "@/lib/catalog";
import { fetchReleasesFeed } from "@/lib/releases";

export const revalidate = 300;

export const metadata: Metadata = {
  title: "Android 13+ & OEM Setup Guides — MAX AI / JARVIS",
  description:
    "Fix Android 13–15+ Restricted Settings on sideloaded APKs and configure battery/autostart exemptions on Samsung, Xiaomi, OPPO, Realme, OnePlus, Vivo, and Pixel.",
};

export default async function GuidesPage() {
  const feed = await fetchReleasesFeed();

  return (
    <div id="top" className="flex min-h-screen flex-col overflow-x-clip">
      <SiteHeader latestTag={feed.latest.tagName} currentPath="/guides" />

      <main className="mx-auto w-full max-w-6xl flex-1 space-y-12 px-4 py-10 sm:px-6 sm:py-14">
        <div className="flex flex-col justify-between gap-4 border-b border-[var(--border-subtle)] pb-8 md:flex-row md:items-end">
          <div className="max-w-2xl">
            <p className="font-mono text-xs font-medium uppercase tracking-wider text-[var(--text-muted)]">
              First-Run Troubleshooting &amp; OEM Playbooks
            </p>
            <h1 className="mt-2 text-3xl font-semibold tracking-tight text-[var(--text-primary)] sm:text-4xl">
              Device Setup &amp; Permissions Guides
            </h1>
            <p className="mt-3 text-base leading-relaxed text-[var(--text-muted)]">
              Resolve Android 13–15+ Restricted Settings on direct APK installs and prevent vendor battery managers from pausing background voice listening.
            </p>
          </div>

          <Link
            href="/commands"
            className="btn-tactile touch-target inline-flex shrink-0 items-center gap-2 rounded-xl border border-[var(--btn-secondary-border)] bg-[var(--btn-secondary-bg)] px-4 py-2.5 text-sm font-medium text-[var(--text-primary)] hover:bg-[var(--btn-secondary-bg-hover)]"
          >
            <span>Browse Built-in Commands</span>
            <ArrowRight className="h-4 w-4" aria-hidden="true" />
          </Link>
        </div>

        <section
          id="restricted-settings"
          aria-labelledby="restricted-heading"
          className="surface-card scroll-mt-24 border-[var(--border-warning)] p-5 sm:p-7"
        >
          <div className="flex flex-col gap-5 lg:flex-row lg:items-start lg:justify-between">
            <div className="max-w-2xl space-y-3">
              <div className="inline-flex items-center gap-2 rounded-full border border-[var(--border-warning)] bg-[var(--bg-tint-warning)] px-3 py-1 text-xs font-medium text-[var(--status-warning)]">
                <ShieldAlert className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                <span>Direct APK Sideload Helper</span>
              </div>
              <h2
                id="restricted-heading"
                className="text-xl font-semibold tracking-tight text-[var(--text-primary)] sm:text-2xl"
              >
                {RESTRICTED_SETTINGS_GUIDE.title}
              </h2>
              <p className="text-sm leading-relaxed text-[var(--text-muted)]">
                {RESTRICTED_SETTINGS_GUIDE.appliesTo} {RESTRICTED_SETTINGS_GUIDE.whyItHappens}
              </p>
            </div>

            <div className="surface-elevated w-full p-4 lg:max-w-xl">
              <ol className="space-y-3 text-sm text-[var(--text-secondary)]">
                {RESTRICTED_SETTINGS_GUIDE.steps.map((step, index) => (
                  <li key={step} className="flex items-start gap-3">
                    <span className="inline-flex h-6 w-6 shrink-0 items-center justify-center rounded-full border border-[var(--border-subtle)] bg-[var(--bg-surface)] font-mono text-xs font-semibold text-[var(--accent-link)]">
                      {index + 1}
                    </span>
                    <span className="leading-relaxed">{step}</span>
                  </li>
                ))}
              </ol>
            </div>
          </div>
        </section>

        <section
          id="channels"
          aria-labelledby="channels-heading"
          className="grid grid-cols-1 gap-4 scroll-mt-24 md:grid-cols-2"
        >
          <article className="surface-card space-y-2.5 p-5 sm:p-6">
            <div className="flex items-center gap-2 text-sm font-semibold text-[var(--text-primary)]">
              <Smartphone className="h-4 w-4 text-[var(--accent-link)]" aria-hidden="true" />
              <h2 id="channels-heading">Direct GitHub / Portal APK</h2>
            </div>
            <p className="text-sm leading-relaxed text-[var(--text-muted)]">
              Ships full in-app GitHub Release OTA verification (permanent cert{" "}
              <code className="font-mono text-xs text-[var(--text-secondary)]">
                65bd8241...
              </code>
              ), direct telephony shortcuts when permitted, and the built-in Android 13+ Restricted Settings shortcut card.
            </p>
          </article>

          <article className="surface-card space-y-2.5 p-5 sm:p-6">
            <div className="flex items-center gap-2 text-sm font-semibold text-[var(--text-primary)]">
              <BatteryCharging className="h-4 w-4 text-[var(--status-verified)]" aria-hidden="true" />
              <h2>Play Distribution Build</h2>
            </div>
            <p className="text-sm leading-relaxed text-[var(--text-muted)]">
              Strips <code className="font-mono text-xs text-[var(--text-secondary)]">REQUEST_INSTALL_PACKAGES</code> and restricted SMS/Call permissions statically from the bundle manifest, routes dial/SMS prompts cleanly through your system dialer/messaging chooser, and keeps Accessibility strictly optional.
            </p>
          </article>
        </section>

        <section
          id="oem-battery"
          aria-labelledby="oem-heading"
          className="scroll-mt-24 space-y-6"
        >
          <div className="max-w-2xl">
            <h2
              id="oem-heading"
              className="text-2xl font-semibold tracking-tight text-[var(--text-primary)]"
            >
              OEM Background &amp; Autostart Playbooks
            </h2>
            <p className="mt-2 text-sm leading-relaxed text-[var(--text-muted)]">
              If background wake-word listening pauses after screen lock, apply the exemption for your device brand below (MAX AI Settings also jumps directly to these screens).
            </p>
          </div>

          <div className="grid grid-cols-1 gap-4 md:grid-cols-2 lg:grid-cols-3">
            {OEM_GUIDES.map((guide) => (
              <article
                key={guide.id}
                id={`oem-${guide.id}`}
                className="surface-card flex flex-col gap-4 p-5 sm:p-6"
              >
                <div>
                  <h3 className="text-base font-semibold text-[var(--text-primary)]">
                    {guide.brand}
                  </h3>
                  <p className="mt-1 text-xs leading-relaxed text-[var(--text-muted)]">
                    {guide.marketNote}
                  </p>
                </div>

                <ol className="space-y-2.5 text-sm text-[var(--text-secondary)]">
                  {guide.steps.map((step, index) => (
                    <li key={step} className="flex items-start gap-2.5">
                      <span className="mt-0.5 font-mono text-xs font-semibold text-[var(--accent-link)]">
                        {index + 1}.
                      </span>
                      <span className="leading-relaxed">{step}</span>
                    </li>
                  ))}
                </ol>
              </article>
            ))}
          </div>
        </section>
      </main>

      <SiteFooter
        latestTag={feed.latest.tagName}
        latestHtmlUrl={feed.latest.htmlUrl}
      />
    </div>
  );
}
