"use client";

import { useState } from "react";
import { ChevronDown, Download, ExternalLink, GitCommitHorizontal } from "lucide-react";
import { type ReleaseSummary, formatReleaseDate } from "@/lib/releases";

interface ReleaseHistoryProps {
  releases: ReleaseSummary[];
}

export function ReleaseHistory({ releases }: ReleaseHistoryProps) {
  const [expandedTag, setExpandedTag] = useState<string | null>(
    releases[0]?.tagName ?? null
  );

  return (
    <section
      id="releases"
      aria-labelledby="releases-heading"
      className="mx-auto max-w-6xl px-4 py-14 sm:px-6 sm:py-16"
    >
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div className="max-w-2xl">
          <p className="font-mono text-xs font-medium uppercase tracking-wider text-[var(--cobalt-400)]">
            GitHub Releases Feed
          </p>
          <h2
            id="releases-heading"
            className="mt-2 text-2xl font-semibold tracking-tight text-[var(--text-primary)] sm:text-3xl"
          >
            Release history &amp; archived APKs
          </h2>
          <p className="mt-2 text-sm leading-relaxed text-[var(--text-muted)]">
            Every APK is compiled from source in GitHub Actions with JVM unit tests,
            16KB page alignment, and SHA-256 verification.
          </p>
        </div>
      </div>

      <div className="mt-7 space-y-3">
        {releases.map((release) => {
          const isExpanded = expandedTag === release.tagName;
          const panelId = `release-panel-${release.tagName}`;
          const recommendedApk = release.apks[0];

          return (
            <article key={release.tagName} className="surface-card overflow-hidden">
              <div className="flex flex-col gap-3 p-4 sm:flex-row sm:items-center sm:justify-between sm:p-5">
                <div className="min-w-0">
                  <div className="flex flex-wrap items-center gap-2">
                    <h3 className="text-base font-semibold text-[var(--text-primary)]">
                      {release.name}
                    </h3>
                    {release.isLatest ? (
                      <span className="rounded-full border border-[var(--border-verified)] bg-[var(--bg-tint-verified)] px-2.5 py-0.5 text-[11px] font-semibold text-[var(--status-verified)]">
                        Latest • Permanent Cert
                      </span>
                    ) : (
                      <span className="rounded-full border border-[var(--border-subtle)] bg-[var(--bg-elevated)] px-2.5 py-0.5 font-mono text-[11px] text-[var(--text-muted)]">
                        {release.tagName}
                      </span>
                    )}
                    <span className="font-mono text-xs text-[var(--text-muted)] tabular-nums">
                      {formatReleaseDate(release.publishedAt)}
                    </span>
                  </div>
                </div>

                <div className="flex flex-wrap items-center gap-2">
                  {recommendedApk ? (
                    <a
                      href={recommendedApk.downloadUrl}
                      className="interactive-control inline-flex items-center gap-1.5 rounded-xl border border-[var(--btn-secondary-border)] bg-[var(--btn-secondary-bg)] px-3 py-2 text-xs font-medium text-[var(--text-primary)] hover:bg-[var(--btn-secondary-bg-hover)]"
                    >
                      <Download className="h-3.5 w-3.5 text-[var(--accent-primary)]" aria-hidden="true" />
                      <span>{recommendedApk.archBadge}</span>
                    </a>
                  ) : null}

                  <a
                    href={release.htmlUrl}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="interactive-control inline-flex items-center gap-1.5 rounded-xl border border-[var(--btn-secondary-border)] bg-[var(--btn-secondary-bg)] px-3 py-2 text-xs font-medium text-[var(--text-secondary)] hover:bg-[var(--btn-secondary-bg-hover)]"
                  >
                    <span>Notes</span>
                    <ExternalLink className="h-3.5 w-3.5" aria-hidden="true" />
                  </a>

                  <button
                    type="button"
                    aria-expanded={isExpanded}
                    aria-controls={panelId}
                    onClick={() =>
                      setExpandedTag(isExpanded ? null : release.tagName)
                    }
                    className="interactive-control inline-flex items-center gap-1.5 rounded-xl border border-[var(--border-subtle)] bg-[var(--bg-elevated)] px-3 py-2 text-xs font-medium text-[var(--text-secondary)] hover:border-[var(--border-strong)] hover:text-[var(--text-primary)]"
                  >
                    <span>{isExpanded ? "Hide details" : "View details"}</span>
                    <ChevronDown
                      className={`h-3.5 w-3.5 transition-transform duration-200 ${
                        isExpanded ? "rotate-180" : ""
                      }`}
                      aria-hidden="true"
                    />
                  </button>
                </div>
              </div>

              {isExpanded ? (
                <div
                  id={panelId}
                  className="border-t border-[var(--border-subtle)] bg-[var(--bg-elevated)] px-4 py-4 sm:px-5"
                >
                  {release.highlights.length > 0 ? (
                    <ul className="space-y-2">
                      {release.highlights.map((line) => (
                        <li
                          key={line}
                          className="flex items-start gap-2 text-xs leading-relaxed text-[var(--text-secondary)] sm:text-sm"
                        >
                          <GitCommitHorizontal
                            className="mt-0.5 h-4 w-4 shrink-0 text-[var(--cobalt-400)]"
                            aria-hidden="true"
                          />
                          <span className="min-w-0 break-words">{line}</span>
                        </li>
                      ))}
                    </ul>
                  ) : null}

                  <div className="mt-4 grid grid-cols-1 gap-2 sm:flex sm:flex-wrap">
                    {release.apks.map((apk) => (
                      <a
                        key={apk.name}
                        href={apk.downloadUrl}
                        title={apk.name}
                        className="interactive-control inline-flex max-w-full items-center justify-between gap-2 rounded-lg border border-[var(--border-subtle)] bg-[var(--bg-surface)] px-3 py-2 text-xs text-[var(--text-secondary)] hover:border-[var(--border-accent)] hover:text-[var(--text-primary)] sm:justify-start"
                      >
                        <span className="inline-flex min-w-0 items-center gap-2">
                          <Download className="h-3.5 w-3.5 shrink-0 text-[var(--cobalt-400)]" aria-hidden="true" />
                          <span className="truncate font-mono">{apk.name}</span>
                        </span>
                        <span className="shrink-0 font-mono text-[var(--text-muted)] tabular-nums">
                          ({apk.sizeLabel})
                        </span>
                      </a>
                    ))}
                  </div>
                </div>
              ) : null}
            </article>
          );
        })}
      </div>
    </section>
  );
}
