"use client";

import { useEffect, useRef, useState } from "react";
import {
  Check,
  ChevronDown,
  Copy,
  Download,
  ExternalLink,
  FileCheck2,
  RefreshCw,
  ShieldCheck,
  Smartphone,
} from "lucide-react";
import { PhoneTransferPanel } from "@/components/PhoneTransferPanel";
import type { DeviceGuidance } from "@/lib/device-hint";
import {
  type ApkVariantId,
  RELEASE_SIGNING_CERT_SHA256,
  type ReleaseSummary,
  formatReleaseDate,
} from "@/lib/releases";
import { handleRovingTabKey } from "@/lib/tabs";

interface ApkDownloadWorkbenchProps {
  release: ReleaseSummary;
  source: "live" | "snapshot";
  isSyncing: boolean;
  syncNotice: string | null;
  onSyncLatest: () => Promise<void>;
  selectedVariantId: ApkVariantId;
  onSelectVariant: (variant: ApkVariantId) => void;
  deviceGuidance?: DeviceGuidance | null;
  portalUrl?: string;
}

export function ApkDownloadWorkbench({
  release,
  source,
  isSyncing,
  syncNotice,
  onSyncLatest,
  selectedVariantId,
  onSelectVariant,
  deviceGuidance = null,
  portalUrl = "https://jarvis-maxai.vercel.app/#downloads",
}: ApkDownloadWorkbenchProps) {
  const [copiedKey, setCopiedKey] = useState<"sha" | "cert" | null>(null);
  const [detailsOpen, setDetailsOpen] = useState(false);
  const copyTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);

  useEffect(() => {
    return () => {
      if (copyTimerRef.current) clearTimeout(copyTimerRef.current);
    };
  }, []);

  const selectedApk =
    release.apks.find((apk) => apk.id === selectedVariantId) ?? release.apks[0];

  const handleCopy = async (value: string, key: "sha" | "cert") => {
    try {
      await navigator.clipboard.writeText(value);
      setCopiedKey(key);
      if (copyTimerRef.current) clearTimeout(copyTimerRef.current);
      copyTimerRef.current = setTimeout(() => setCopiedKey(null), 2200);
    } catch {
      setCopiedKey(null);
    }
  };

  if (!selectedApk) return null;

  const tabIds = release.apks.map((apk) => `tab-${apk.id}`);

  return (
    <section
      aria-labelledby="apk-picker-heading"
      className="surface-card p-5 sm:p-6"
    >
      <div className="flex flex-wrap items-center justify-between gap-2.5 border-b border-[var(--border-subtle)] pb-4">
        <div className="flex flex-wrap items-center gap-2.5">
          <span className="inline-flex items-center gap-1.5 rounded-full border border-[var(--border-verified)] bg-[var(--bg-tint-verified)] px-3 py-1 text-xs font-medium text-[var(--status-verified)]">
            <ShieldCheck className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
            <span>
              {source === "live"
                ? "Live GitHub Release"
                : `Verified ${release.tagName} Snapshot`}
            </span>
          </span>
          <h2
            id="apk-picker-heading"
            className="text-base font-semibold tracking-tight text-[var(--text-primary)] sm:text-lg"
          >
            Pick Android APK
          </h2>
        </div>

        <span className="font-mono text-xs text-[var(--text-muted)] tabular-nums">
          {release.tagName} • {formatReleaseDate(release.publishedAt)}
        </span>
      </div>

      {syncNotice ? (
        <p
          role="status"
          aria-live="polite"
          className="mt-3.5 rounded-xl border border-[var(--border-subtle)] bg-[var(--bg-elevated)] px-3.5 py-2.5 text-xs leading-relaxed text-[var(--text-secondary)]"
        >
          {syncNotice}
        </p>
      ) : null}

      <p
        aria-live="polite"
        className="mt-3.5 flex flex-wrap items-center gap-1.5 rounded-xl border border-[var(--border-subtle)] bg-[var(--bg-elevated)] px-3.5 py-2.5 text-xs leading-relaxed text-[var(--text-secondary)]"
      >
        {deviceGuidance?.kind === "desktop" ? (
          <>
            <span className="font-mono font-medium text-[var(--accent-link)] sm:hidden">
              Android 10+ APK Guide:
            </span>
            <span className="text-[var(--text-muted)] sm:hidden">
              Select arm64-v8a Release for most Android 10+ phones, or open the phone QR below.
            </span>
            <span className="hidden font-mono font-medium text-[var(--accent-link)] sm:inline">
              {deviceGuidance.badge}:
            </span>
            <span className="hidden text-[var(--text-muted)] sm:inline">
              {deviceGuidance.detail}
            </span>
          </>
        ) : (
          <>
            <span className="font-mono font-medium text-[var(--accent-link)]">
              {deviceGuidance?.badge ?? "Android 10+ APK Guide"}:
            </span>
            <span className="text-[var(--text-muted)]">
              {deviceGuidance?.detail ??
                "Select 64-bit ARM Release for most Android phones, or open the phone QR below on desktop."}
            </span>
          </>
        )}
      </p>

      <div
        role="tablist"
        aria-label="APK ABI and build variants"
        className="mt-4 grid grid-cols-1 gap-2.5 sm:grid-cols-3"
      >
        {release.apks.map((apk, index) => {
          const isSelected = apk.id === selectedApk.id;
          return (
            <button
              key={apk.id}
              type="button"
              role="tab"
              id={`tab-${apk.id}`}
              aria-selected={isSelected}
              aria-controls={`panel-${apk.id}`}
              tabIndex={isSelected ? 0 : -1}
              onClick={() => onSelectVariant(apk.id)}
              onKeyDown={(event) =>
                handleRovingTabKey(event, index, tabIds, (nextIdx) => {
                  const target = release.apks[nextIdx];
                  if (target) onSelectVariant(target.id);
                })
              }
              className={`btn-tactile touch-target flex flex-col items-start rounded-xl border px-3.5 py-3 text-left ${
                isSelected
                  ? "border-[var(--border-accent)] bg-[var(--bg-tint-accent)] text-[var(--text-primary)]"
                  : "border-[var(--border-subtle)] bg-[var(--bg-elevated)] text-[var(--text-muted)] hover:border-[var(--border-strong)] hover:text-[var(--text-primary)]"
              }`}
            >
              <div className="flex w-full flex-wrap items-center justify-between gap-1.5">
                <span className="whitespace-nowrap font-mono text-xs font-medium text-[var(--accent-link)]">
                  {apk.archBadge}
                </span>
                {apk.recommended ? (
                  <span className="shrink-0 whitespace-nowrap rounded-full bg-[var(--bg-tint-verified)] px-2 py-0.5 text-xs font-semibold text-[var(--status-verified)]">
                    Recommended
                  </span>
                ) : null}
              </div>
              <span className="mt-1 text-sm font-semibold text-[var(--text-primary)]">
                {apk.label}
              </span>
              <span className="mt-0.5 font-mono text-xs text-[var(--text-muted)] tabular-nums">
                {apk.sizeLabel}
              </span>
            </button>
          );
        })}
      </div>

      <div
        role="tabpanel"
        id={`panel-${selectedApk.id}`}
        aria-labelledby={`tab-${selectedApk.id}`}
        className="surface-elevated mt-4 p-4 sm:p-5"
      >
        <div className="flex flex-col gap-2.5 sm:flex-row sm:items-start sm:justify-between">
          <div className="min-w-0 flex-1">
            <p className="font-mono text-xs text-[var(--text-muted)] break-all">
              {selectedApk.name}
            </p>
            <p className="mt-1.5 text-sm leading-relaxed text-[var(--text-secondary)]">
              {selectedApk.description}
            </p>
          </div>
          <div className="inline-flex w-fit shrink-0 items-center gap-1.5 rounded-lg border border-[var(--border-subtle)] bg-[var(--bg-surface)] px-3 py-1.5 font-mono text-xs text-[var(--text-secondary)] tabular-nums">
            <Smartphone className="h-3.5 w-3.5 text-[var(--accent-link)]" aria-hidden="true" />
            <span>{selectedApk.sizeLabel}</span>
          </div>
        </div>

        <div className="mt-4 flex flex-col gap-2.5 sm:flex-row sm:items-center">
          <a
            href={selectedApk.downloadUrl}
            className="btn-primary-cta btn-tactile touch-target inline-flex flex-1 items-center justify-center gap-2 whitespace-nowrap rounded-xl px-4 py-3 text-sm font-semibold"
          >
            <Download className="h-4 w-4 shrink-0" aria-hidden="true" />
            <span>
              Download {selectedApk.archBadge}{" "}
              {selectedApk.debuggable ? "Debug " : ""}APK
            </span>
          </a>

          {release.checksumFileUrl ? (
            <a
              href={release.checksumFileUrl}
              className="btn-tactile touch-target inline-flex items-center justify-center gap-2 rounded-xl border border-[var(--btn-secondary-border)] bg-[var(--btn-secondary-bg)] px-4 py-3 text-sm font-medium text-[var(--text-secondary)] hover:bg-[var(--btn-secondary-bg-hover)] hover:text-[var(--text-primary)]"
            >
              <FileCheck2 className="h-4 w-4 shrink-0" aria-hidden="true" />
              <span>SHA256SUMS.txt</span>
            </a>
          ) : null}
        </div>

        {selectedApk.sha256 ? (
          <div className="mt-3.5 flex flex-col gap-2.5 rounded-xl border border-[var(--border-subtle)] bg-[var(--bg-surface)] px-3.5 py-3 sm:flex-row sm:items-center sm:justify-between">
            <div className="min-w-0">
              <span className="block text-xs font-medium text-[var(--text-muted)]">
                SHA-256 Digest
              </span>
              <code className="mt-0.5 block font-mono text-xs text-[var(--text-secondary)] truncate">
                {selectedApk.sha256}
              </code>
            </div>
            <button
              type="button"
              onClick={() => handleCopy(selectedApk.sha256!, "sha")}
              className="btn-tactile touch-target inline-flex shrink-0 items-center justify-center gap-1.5 rounded-lg border border-[var(--btn-secondary-border)] bg-[var(--btn-secondary-bg)] px-3.5 py-2 text-xs font-medium text-[var(--text-primary)] hover:bg-[var(--btn-secondary-bg-hover)]"
            >
              {copiedKey === "sha" ? (
                <>
                  <Check className="h-3.5 w-3.5 text-[var(--status-verified)]" aria-hidden="true" />
                  <span>Copied hash</span>
                </>
              ) : (
                <>
                  <Copy className="h-3.5 w-3.5" aria-hidden="true" />
                  <span>Copy SHA-256</span>
                </>
              )}
            </button>
          </div>
        ) : null}

        <PhoneTransferPanel
          apkName={selectedApk.name}
          apkUrl={selectedApk.downloadUrl}
          portalUrl={portalUrl}
        />

        <div className="mt-3.5 flex flex-wrap items-center justify-between gap-2.5 border-t border-[var(--border-subtle)] pt-3">
          <button
            type="button"
            aria-expanded={detailsOpen}
            aria-controls="workbench-technical-details"
            onClick={() => setDetailsOpen((prev) => !prev)}
            className="btn-tactile touch-target inline-flex items-center gap-1.5 rounded-lg border border-[var(--border-subtle)] bg-[var(--bg-surface)] px-3 py-2 text-xs font-medium text-[var(--text-secondary)] hover:border-[var(--border-strong)] hover:text-[var(--text-primary)]"
          >
            <span>
              {detailsOpen ? "Hide technical details" : "Show technical details"}
            </span>
            <ChevronDown
              className={`h-3.5 w-3.5 transition-transform duration-200 ${
                detailsOpen ? "rotate-180" : ""
              }`}
              aria-hidden="true"
            />
          </button>

          <div className="flex flex-wrap items-center gap-2.5">
            <button
              type="button"
              onClick={onSyncLatest}
              disabled={isSyncing}
              className="btn-tactile touch-target inline-flex items-center gap-1.5 rounded-lg border border-[var(--border-subtle)] bg-[var(--bg-surface)] px-3 py-2 text-xs font-medium text-[var(--text-secondary)] hover:border-[var(--border-strong)] hover:text-[var(--text-primary)] disabled:cursor-not-allowed disabled:opacity-60"
            >
              <RefreshCw
                className={`h-3.5 w-3.5 ${isSyncing ? "animate-spin" : ""}`}
                aria-hidden="true"
              />
              <span>{isSyncing ? "Checking..." : "Refresh release"}</span>
            </button>

            <a
              href={release.htmlUrl}
              target="_blank"
              rel="noopener noreferrer"
              className="btn-tactile touch-target inline-flex items-center gap-1.5 rounded-lg border border-[var(--border-subtle)] bg-[var(--bg-surface)] px-3 py-2 text-xs font-medium text-[var(--text-secondary)] hover:border-[var(--border-strong)] hover:text-[var(--text-primary)]"
            >
              <span>View release</span>
              <ExternalLink className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
            </a>
          </div>
        </div>

        <div
          id="workbench-technical-details"
          data-open={detailsOpen ? "true" : "false"}
          aria-hidden={!detailsOpen}
          className="disclosure-region"
        >
          <div className="disclosure-inner">
            <div className="mt-3.5 space-y-3 border-t border-[var(--border-subtle)] pt-3.5">
              <dl className="grid grid-cols-1 gap-3 text-xs sm:grid-cols-3">
                <div>
                  <dt className="text-[var(--text-muted)]">Package ID</dt>
                  <dd className="mt-0.5 font-mono text-[var(--text-primary)] break-all">
                    {selectedApk.packageId}
                  </dd>
                </div>
                <div>
                  <dt className="text-[var(--text-muted)]">Compatibility</dt>
                  <dd className="mt-0.5 font-mono text-[var(--text-primary)]">
                    Android 10+ (API 29-37)
                  </dd>
                </div>
                <div>
                  <dt className="text-[var(--text-muted)]">Build Profile</dt>
                  <dd className="mt-0.5 font-mono text-[var(--text-primary)]">
                    {selectedApk.debuggable
                      ? "Debuggable + 16KB aligned"
                      : "Release R8 + 16KB aligned"}
                  </dd>
                </div>
              </dl>

              {selectedApk.sha256 ? (
                <div className="text-xs">
                  <span className="text-[var(--text-muted)]">
                    Full APK SHA-256:
                  </span>
                  <code className="mt-1 block rounded-lg border border-[var(--border-subtle)] bg-[var(--bg-canvas)] p-2.5 font-mono text-xs text-[var(--text-secondary)] break-all">
                    {selectedApk.sha256}
                  </code>
                </div>
              ) : null}

              <div className="flex flex-wrap items-center justify-between gap-2.5 rounded-xl border border-[var(--border-subtle)] bg-[var(--bg-surface)] px-3.5 py-2.5 text-xs">
                <span className="min-w-0 text-[var(--text-muted)]">
                  Permanent APK Signing Cert:{" "}
                  <code className="font-mono text-[var(--text-secondary)]">
                    {RELEASE_SIGNING_CERT_SHA256.slice(0, 16)}...
                  </code>
                </span>
                <button
                  type="button"
                  onClick={() => handleCopy(RELEASE_SIGNING_CERT_SHA256, "cert")}
                  className="btn-tactile touch-target inline-flex items-center gap-1.5 rounded-lg border border-[var(--btn-secondary-border)] bg-[var(--btn-secondary-bg)] px-3 py-1.5 text-xs font-medium text-[var(--accent-link)] hover:bg-[var(--btn-secondary-bg-hover)]"
                >
                  {copiedKey === "cert" ? (
                    <>
                      <Check className="h-3.5 w-3.5 text-[var(--status-verified)]" aria-hidden="true" />
                      <span>Copied cert</span>
                    </>
                  ) : (
                    <>
                      <Copy className="h-3.5 w-3.5" aria-hidden="true" />
                      <span>Copy cert digest</span>
                    </>
                  )}
                </button>
              </div>
            </div>
          </div>
        </div>

        <span className="sr-only" aria-live="polite">
          {copiedKey === "sha"
            ? "Copied APK SHA-256 digest to clipboard."
            : copiedKey === "cert"
              ? "Copied permanent signing certificate SHA-256 to clipboard."
              : ""}
        </span>
      </div>
    </section>
  );
}
