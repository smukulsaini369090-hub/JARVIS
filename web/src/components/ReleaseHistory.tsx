"use client";

import { useState } from "react";
import {
  ChevronDown,
  Download,
  ExternalLink,
  GitCommitHorizontal,
} from "lucide-react";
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
      className="mx-auto max-w-6xl scroll-mt-24 px-4 py-12 sm:px-6 sm:py-16"
    >
      <div className="max-w-2xl">
        <p className="font-mono text-xs font-medium uppercase tracking-wider text-[var(--text-muted)]">
          GitHub Releases Feed
        </p>
        <h2
          id="releases-heading"
          className="mt-2 text-2xl font-semibold tracking-tight text-[var(--text-primary)] sm:text-3xl"
        >
          Release history &amp; archived APKs
        </h2>
        <p className="mt-2.5 max-w-[60ch] text-base leading-relaxed text-[var(--text-muted)]">
          Every APK is compiled from source in GitHub Actions with JVM unit tests,
          16KB page alignment, and SHA-256 verification.
        </p>
      </div>

      <div className="mt-8 space-y-3.5">
        {releases.map((release) => {
          const isExpanded = expandedTag === release.tagName;
          const panelId = `release-panel-${release.tagName}`;
          const recommendedApk = release.apks[0];

          return (
            <article key={release.tagName} className="surface-card overflow-hidden">
              <div className="flex flex-col gap-3.5 p-5 sm:flex-row sm:items-center sm:justify-between">
                <div className="min-w-0">
                  <div className="flex flex-wrap items-center gap-2.5">
                    <h3 className="text-base font-semibold text-[var(--text-primary)]">
                      {release.name}
                    </h3>
                    {release.isLatest ? (
                      <span className="rounded-full border border-[var(--border-verified)] bg-[var(--bg-tint-verified)] px-2.5 py-0.5 text-xs font-semibold text-[var(--status-verified)]">
                        Latest • Permanent Cert
                      </span>
                    ) : (
                      <span className="rounded-full border border-[var(--border-subtle)] bg-[var(--bg-elevated)] px-2.5 py-0.5 font-mono text-xs text-[var(--text-muted)]">
                        {release.tagName}
                      </span>
                    )}
                    <span className="font-mono text-xs text-[var(--text-muted)] tabular-nums">
                      {formatReleaseDate(release.publishedAt)}
                    </span>
                  </div>
                </div>

                <div className="flex flex-wrap items-center gap-2.5">
                  {recommendedApk ? (
                    <a
                      href={recommendedApk.downloadUrl}
                      className="btn-tactile touch-target inline-flex items-center gap-1.5 rounded-xl border border-[var(--btn-secondary-border)] bg-[var(--btn-secondary-bg)] px-3.5 py-2 text-xs font-medium text-[var(--text-primary)] hover:bg-[var(--btn-secondary-bg-hover)]"
                    >
                      <Download
                        className="h-3.5 w-3.5 text-[var(--accent-link)]"
                        aria-hidden="true"
                      />
                      <span>{recommendedApk.archBadge}</span>
                    </a>
                  ) : null}

                  <a
                    href={release.htmlUrl}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="btn-tactile touch-target inline-flex items-center gap-1.5 rounded-xl border border-[var(--btn-secondary-border)] bg-[var(--btn-secondary-bg)] px-3.5 py-2 text-xs font-medium text-[var(--text-secondary)] hover:bg-[var(--btn-secondary-bg-hover)] hover:text-[var(--text-primary)]"
                  >
                    <span>View notes</span>
                    <ExternalLink className="h-3.5 w-3.5" aria-hidden="true" />
                  </a>

                  <button
                    type="button"
                    aria-expanded={isExpanded}
                    aria-controls={panelId}
                    onClick={() =>
                      setExpandedTag(isExpanded ? null : release.tagName)
                    }
                    className="btn-tactile touch-target inline-flex items-center gap-1.5 rounded-xl border border-[var(--border-subtle)] bg-[var(--bg-elevated)] px-3.5 py-2 text-xs font-medium text-[var(--text-secondary)] hover:border-[var(--border-strong)] hover:text-[var(--text-primary)]"
                  >
                    <span>
                      {isExpanded ? "Hide release details" : "Show release details"}
                    </span>
                    <ChevronDown
                      className={`h-3.5 w-3.5 transition-transform duration-200 ${
                        isExpanded ? "rotate-180" : ""
                      }`}
                      aria-hidden="true"
                    />
                  </button>
                </div>
              </div>

              <div
                id={panelId}
                data-open={isExpanded ? "true" : "false"}
                aria-hidden={!isExpanded}
                className="disclosure-region"
              >
                <div className="disclosure-inner">
                  <div className="border-t border-[var(--border-subtle)] bg-[var(--bg-elevated)] p-5">
                    {release.highlights.length > 0 ? (
                      <ul className="space-y-2">
                        {release.highlights.map((line) => {
                          const match = line.match(/^([a-z]+(?:\([^)]+\))?):\s*(.+)$/i);
                          const tag = match?.[1] ?? null;
                          const body = match?.[2] ?? line;
                          return (
                            <li
                              key={line}
                              className="flex items-start gap-2.5 text-sm leading-relaxed text-[var(--text-secondary)]"
                            >
                              <GitCommitHorizontal
                                className="mt-1 h-4 w-4 shrink-0 text-[var(--text-muted)]"
                                aria-hidden="true"
                              />
                              <span className="min-w-0 break-words">
                                {tag ? (
                                  <span className="mr-2 inline-flex rounded-md border border-[var(--border-subtle)] bg-[var(--bg-surface)] px-1.5 py-0.5 font-mono text-xs font-medium text-[var(--accent-link)]">
                                    {tag}
                                  </span>
                                ) : null}
                                {body}
                              </span>
                            </li>
                          );
                        })}
                      </ul>
                    ) : null}

                    <div className="mt-4 grid grid-cols-1 gap-2.5 sm:flex sm:flex-wrap">
                      {release.apks.map((apk) => (
                        <a
                          key={apk.name}
                          href={apk.downloadUrl}
                          title={apk.name}
                          className="btn-tactile touch-target inline-flex max-w-full items-center justify-between gap-2.5 rounded-xl border border-[var(--border-subtle)] bg-[var(--bg-surface)] px-3.5 py-2.5 text-xs text-[var(--text-secondary)] hover:border-[var(--border-accent)] hover:text-[var(--text-primary)] sm:justify-start"
                        >
                          <span className="inline-flex min-w-0 items-center gap-2">
                            <Download
                              className="h-3.5 w-3.5 shrink-0 text-[var(--accent-link)]"
                              aria-hidden="true"
                            />
                            <span className="truncate font-mono">{apk.name}</span>
                          </span>
                          <span className="shrink-0 font-mono text-[var(--text-muted)] tabular-nums">
                            ({apk.sizeLabel})
                          </span>
                        </a>
                      ))}
                    </div>
                  </div>
                </div>
              </div>
            </article>
          );
        })}
      </div>
    </section>
  );
}
