"use client";

import { useEffect, useRef, useState } from "react";
import { ArrowDownRight, CheckCircle2 } from "lucide-react";
import { ApkDownloadWorkbench } from "@/components/ApkDownloadWorkbench";
import { ChannelComparison } from "@/components/ChannelComparison";
import { InstallStateSwitcher } from "@/components/InstallStateSwitcher";
import { MaxAiDevicePreview } from "@/components/MaxAiDevicePreview";
import { ReleaseHistory } from "@/components/ReleaseHistory";
import { VerificationTabs } from "@/components/VerificationTabs";
import {
  type DeviceGuidance,
  detectDeviceGuidance,
  readClientDeviceSignals,
} from "@/lib/device-hint";
import {
  type ApkVariantId,
  GITHUB_RELEASES_API,
  type PortalReleaseFeed,
  parseGitHubReleasesPayload,
} from "@/lib/releases";

interface PortalReleaseSectionProps {
  initialFeed: PortalReleaseFeed;
  capabilitiesSlot: React.ReactNode;
}

export function PortalReleaseSection({
  initialFeed,
  capabilitiesSlot,
}: PortalReleaseSectionProps) {
  const [feed, setFeed] = useState<PortalReleaseFeed>(initialFeed);
  const [selectedVariantId, setSelectedVariantId] = useState<ApkVariantId>(
    "arm64-v8a-release"
  );
  const manualSelectionRef = useRef(false);
  const [deviceGuidance, setDeviceGuidance] = useState<DeviceGuidance | null>(
    null
  );
  const [isSyncing, setIsSyncing] = useState(false);
  const [syncNotice, setSyncNotice] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    readClientDeviceSignals().then((signals) => {
      if (cancelled) return;
      const guidance = detectDeviceGuidance(signals);
      setDeviceGuidance(guidance);
      if (
        !manualSelectionRef.current &&
        guidance.suggestedVariant === "armeabi-v7a-release"
      ) {
        setSelectedVariantId("armeabi-v7a-release");
      }
    });
    return () => {
      cancelled = true;
    };
  }, []);

  const handleSelectVariant = (variant: ApkVariantId) => {
    manualSelectionRef.current = true;
    setSelectedVariantId(variant);
  };

  const activeApk =
    feed.latest.apks.find((apk) => apk.id === selectedVariantId) ??
    feed.latest.apks[0];

  const handleSyncLatest = async () => {
    setIsSyncing(true);
    setSyncNotice(null);
    try {
      const response = await fetch(GITHUB_RELEASES_API, {
        headers: { Accept: "application/vnd.github+json" },
        cache: "no-store",
      });

      if (!response.ok) {
        setSyncNotice(
          "Could not refresh release metadata. GitHub API returned a temporary rate limit. Existing APK links remain ready to download."
        );
        return;
      }

      const payload = (await response.json()) as unknown;
      const releases = parseGitHubReleasesPayload(payload);
      if (releases.length === 0) {
        setSyncNotice(
          "No published APK releases matched in the GitHub response. Showing cached release metadata instead."
        );
        return;
      }

      setFeed({
        releases,
        latest: releases[0],
        source: "live",
        syncedAtIso: new Date().toISOString(),
      });
      setSyncNotice(`Synced live release metadata (${releases[0].tagName}).`);
    } catch {
      setSyncNotice(
        "Unable to reach GitHub right now. Check your connection and retry, or download directly using the verified links below."
      );
    } finally {
      setIsSyncing(false);
    }
  };

  return (
    <>
      <section
        id="downloads"
        aria-labelledby="hero-heading"
        className="mx-auto max-w-6xl scroll-mt-24 px-4 py-10 sm:px-6 sm:py-16"
      >
        <div className="grid grid-cols-1 items-center gap-8 lg:grid-cols-12 lg:gap-12">
          <div className="lg:col-span-5">
            <div className="inline-flex items-center gap-2 rounded-full border border-[var(--border-verified)] bg-[var(--bg-tint-verified)] px-3 py-1.5 text-xs font-medium text-[var(--status-verified)]">
              <CheckCircle2 className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
              <span>Android 10+ • Permanent OTA Cert</span>
            </div>

            <h1
              id="hero-heading"
              className="mt-4 text-3xl font-semibold tracking-tight text-[var(--text-primary)] sm:text-4xl lg:text-[2.75rem] lg:leading-[1.1]"
            >
              Local-first AI voice &amp; Android automation.
            </h1>

            <p className="mt-3.5 max-w-[56ch] text-base leading-relaxed text-[var(--text-muted)]">
              MAX AI / JARVIS combines offline Vosk wake-word listening, 6-tier
              multi-key &amp; local LiteRT failover, and SQLCipher encryption in
              compact 16KB page-aligned APKs.
            </p>

            <div className="mt-5 flex flex-wrap items-center gap-x-4 gap-y-2 border-t border-[var(--border-subtle)] pt-4 font-mono text-xs text-[var(--text-secondary)] tabular-nums">
              <span>{feed.latest.tagName}</span>
              <span aria-hidden="true" className="text-[var(--text-subtle)]">
                •
              </span>
              <span>API 29-37</span>
              <span aria-hidden="true" className="text-[var(--text-subtle)]">
                •
              </span>
              <span>BYOK Gemini</span>
            </div>

            <a
              href="#install-guide"
              className="interactive-link touch-target mt-3 inline-flex items-center gap-1.5 rounded-lg py-1.5 text-xs font-medium text-[var(--accent-link)] hover:text-[var(--text-primary)]"
            >
              <span>Upgrading from pre-v1.0.4? Check one-time steps</span>
              <ArrowDownRight className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
            </a>

            <MaxAiDevicePreview />
          </div>

          <div className="lg:col-span-7">
            <ApkDownloadWorkbench
              release={feed.latest}
              source={feed.source}
              isSyncing={isSyncing}
              syncNotice={syncNotice}
              onSyncLatest={handleSyncLatest}
              selectedVariantId={selectedVariantId}
              onSelectVariant={handleSelectVariant}
              deviceGuidance={deviceGuidance}
            />
          </div>
        </div>
      </section>

      <section
        id="install-guide"
        aria-labelledby="install-heading"
        className="mx-auto max-w-6xl scroll-mt-24 px-4 py-12 sm:px-6 sm:py-16"
      >
        <div className="surface-card p-5 sm:p-7">
          <InstallStateSwitcher latestTag={feed.latest.tagName} />

          <div className="mt-6">
            <VerificationTabs
              apkFilename={
                activeApk?.name ??
                `JARVIS-${feed.latest.tagName}-arm64-v8a-release.apk`
              }
              expectedSha256={activeApk?.sha256 ?? null}
            />
          </div>
        </div>
      </section>

      {capabilitiesSlot}

      <ChannelComparison />

      <ReleaseHistory releases={feed.releases} />
    </>
  );
}
