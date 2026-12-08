"use client";

import { useEffect, useRef, useState } from "react";
import {
  Check,
  Copy,
  Download,
  ExternalLink,
  FileCheck2,
  RefreshCw,
  ShieldCheck,
  Smartphone,
} from "lucide-react";
import {
  type ApkVariantId,
  RELEASE_SIGNING_CERT_SHA256,
  type ReleaseSummary,
  formatReleaseDate,
} from "@/lib/releases";

interface ApkDownloadWorkbenchProps {
  release: ReleaseSummary;
  source: "live" | "snapshot";
  isSyncing: boolean;
  syncNotice: string | null;
  onSyncLatest: () => Promise<void>;
  selectedVariantId: ApkVariantId;
  onSelectVariant: (variant: ApkVariantId) => void;
}

export function ApkDownloadWorkbench({
  release,
  source,
  isSyncing,
  syncNotice,
  onSyncLatest,
  selectedVariantId,
  onSelectVariant,
}: ApkDownloadWorkbenchProps) {
  const [copiedKey, setCopiedKey] = useState<"sha" | "cert" | null>(null);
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

  const handleTabKeyDown = (
    event: React.KeyboardEvent<HTMLButtonElement>,
    index: number
  ) => {
    if (event.key !== "ArrowRight" && event.key !== "ArrowLeft") return;
    event.preventDefault();
    const nextIndex =
      event.key === "ArrowRight"
        ? (index + 1) % release.apks.length
        : (index - 1 + release.apks.length) % release.apks.length;
    const nextApk = release.apks[nextIndex];
    if (nextApk) {
      onSelectVariant(nextApk.id);
    }
  };

  if (!selectedApk) return null;

  return (
    <section
      aria-labelledby="apk-picker-heading"
      className="surface-card p-5 sm:p-6"
    >
      <div className="flex flex-wrap items-start justify-between gap-3 border-b border-[var(--border-subtle)] pb-4">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-2">
            <span className="inline-flex items-center gap-1.5 rounded-full border border-[var(--border-verified)] bg-[var(--bg-tint-verified)] px-2.5 py-1 text-xs font-medium text-[var(--status-verified)]">
              <ShieldCheck className="h-3.5 w-3.5" aria-hidden="true" />
              <span>{source === "live" ? "Live GitHub Release" : "Verified v1.0.4 Snapshot"}</span>
            </span>
            <span className="font-mono text-xs text-[var(--text-muted)] tabular-nums">
              {release.tagName} • {formatReleaseDate(release.publishedAt)}
            </span>
          </div>
          <h2
            id="apk-picker-heading"
            className="mt-2.5 text-lg font-semibold tracking-tight text-[var(--text-primary)] sm:text-xl"
          >
            Choose your Android APK build
          </h2>
        </div>

        <button
          type="button"
          onClick={onSyncLatest}
          disabled={isSyncing}
          className="interactive-control inline-flex items-center gap-1.5 rounded-xl border border-[var(--btn-secondary-border)] bg-[var(--btn-secondary-bg)] px-3 py-2 text-xs font-medium text-[var(--text-secondary)] hover:bg-[var(--btn-secondary-bg-hover)] disabled:cursor-not-allowed disabled:opacity-60"
        >
          <RefreshCw
            className={`h-3.5 w-3.5 ${isSyncing ? "animate-spin" : ""}`}
            aria-hidden="true"
          />
          <span>{isSyncing ? "Checking..." : "Refresh release"}</span>
        </button>
      </div>

      {syncNotice ? (
        <p
          role="status"
          aria-live="polite"
          className="mt-3 rounded-xl border border-[var(--border-subtle)] bg-[var(--bg-elevated)] px-3.5 py-2.5 text-xs text-[var(--text-secondary)]"
        >
          {syncNotice}
        </p>
      ) : null}

      <div
        role="tablist"
        aria-label="APK ABI and build variants"
        className="mt-4 grid grid-cols-1 gap-2 sm:grid-cols-3"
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
              onKeyDown={(e) => handleTabKeyDown(e, index)}
              className={`interactive-control flex flex-col items-start rounded-xl border px-3.5 py-3 text-left ${
                isSelected
                  ? "border-[var(--border-accent)] bg-[var(--bg-tint-accent)] text-[var(--text-primary)]"
                  : "border-[var(--border-subtle)] bg-[var(--bg-elevated)] text-[var(--text-muted)] hover:border-[var(--border-strong)] hover:text-[var(--text-primary)]"
              }`}
            >
              <div className="flex w-full items-center justify-between gap-2">
                <span className="font-mono text-xs font-medium text-[var(--cobalt-400)]">
                  {apk.archBadge}
                </span>
                {apk.recommended ? (
                  <span className="rounded-full bg-[var(--bg-tint-verified)] px-2 py-0.5 text-[10px] font-semibold text-[var(--status-verified)]">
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
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div className="min-w-0">
            <p className="font-mono text-xs text-[var(--text-muted)] break-all">
              {selectedApk.name}
            </p>
            <p className="mt-1.5 text-sm leading-relaxed text-[var(--text-secondary)]">
              {selectedApk.description}
            </p>
          </div>
          <div className="flex shrink-0 items-center gap-1.5 rounded-lg border border-[var(--border-subtle)] bg-[var(--bg-surface)] px-2.5 py-1.5 font-mono text-xs text-[var(--text-secondary)] tabular-nums">
            <Smartphone className="h-3.5 w-3.5 text-[var(--accent-primary)]" aria-hidden="true" />
            <span>{selectedApk.sizeLabel}</span>
          </div>
        </div>

        <dl className="mt-4 grid grid-cols-1 gap-2.5 border-y border-[var(--border-subtle)] py-3.5 text-xs sm:grid-cols-3">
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
          <div className="mt-4 flex flex-col gap-2 rounded-xl border border-[var(--border-subtle)] bg-[var(--bg-surface)] p-3 sm:flex-row sm:items-center sm:justify-between">
            <div className="min-w-0">
              <span className="block text-[11px] font-medium text-[var(--text-muted)]">
                APK SHA-256 Digest
              </span>
              <code className="mt-0.5 block font-mono text-xs text-[var(--text-secondary)] break-all">
                {selectedApk.sha256}
              </code>
            </div>
            <button
              type="button"
              onClick={() => handleCopy(selectedApk.sha256!, "sha")}
              className="interactive-control inline-flex shrink-0 items-center justify-center gap-1.5 rounded-lg border border-[var(--btn-secondary-border)] bg-[var(--btn-secondary-bg)] px-3 py-2 text-xs font-medium text-[var(--text-primary)] hover:bg-[var(--btn-secondary-bg-hover)]"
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

        <div className="mt-4 flex flex-col gap-2.5 sm:flex-row sm:items-center">
          <a
            href={selectedApk.downloadUrl}
            className="interactive-control inline-flex flex-1 items-center justify-center gap-2 rounded-xl bg-[var(--btn-primary-bg)] px-4 py-3 text-sm font-semibold text-[var(--btn-primary-fg)] hover:bg-[var(--btn-primary-bg-hover)]"
          >
            <Download className="h-4 w-4 shrink-0" aria-hidden="true" />
            <span>Download {selectedApk.shortLabel}</span>
          </a>

          {release.checksumFileUrl ? (
            <a
              href={release.checksumFileUrl}
              className="interactive-control inline-flex items-center justify-center gap-2 rounded-xl border border-[var(--btn-secondary-border)] bg-[var(--btn-secondary-bg)] px-4 py-3 text-sm font-medium text-[var(--text-secondary)] hover:bg-[var(--btn-secondary-bg-hover)] hover:text-[var(--text-primary)]"
            >
              <FileCheck2 className="h-4 w-4 shrink-0" aria-hidden="true" />
              <span>SHA256SUMS.txt</span>
            </a>
          ) : null}

          <a
            href={release.htmlUrl}
            target="_blank"
            rel="noopener noreferrer"
            className="interactive-control inline-flex items-center justify-center gap-1.5 rounded-xl border border-[var(--btn-secondary-border)] bg-[var(--btn-secondary-bg)] px-4 py-3 text-sm font-medium text-[var(--text-secondary)] hover:bg-[var(--btn-secondary-bg-hover)] hover:text-[var(--text-primary)]"
          >
            <span>Release tag</span>
            <ExternalLink className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
          </a>
        </div>

        <div className="mt-4 flex flex-wrap items-center justify-between gap-2 text-xs text-[var(--text-muted)]">
          <span>
            Permanent APK Signing Cert:{" "}
            <code className="font-mono text-[var(--text-secondary)]">
              {RELEASE_SIGNING_CERT_SHA256.slice(0, 16)}...
            </code>
          </span>
          <button
            type="button"
            onClick={() => handleCopy(RELEASE_SIGNING_CERT_SHA256, "cert")}
            className="interactive-control inline-flex items-center gap-1 rounded-md px-2 py-1 text-xs font-medium text-[var(--cobalt-400)] hover:bg-[var(--bg-tint-accent)]"
          >
            {copiedKey === "cert" ? "Cert digest copied" : "Copy full cert SHA-256"}
          </button>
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
