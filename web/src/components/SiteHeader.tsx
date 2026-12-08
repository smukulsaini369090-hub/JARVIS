import { ArrowUpRight, Download } from "lucide-react";
import { JarvisMark } from "@/components/JarvisMark";
import { GITHUB_REPO_URL } from "@/lib/releases";

interface SiteHeaderProps {
  latestTag: string;
}

export function SiteHeader({ latestTag }: SiteHeaderProps) {
  return (
    <header className="glass-bar sticky top-0 z-40">
      <div className="mx-auto flex max-w-6xl items-center justify-between gap-2 px-4 py-3 sm:gap-3 sm:px-6">
        <a
          href="#top"
          className="interactive-link touch-target inline-flex min-w-0 items-center gap-2 rounded-xl px-1 py-1 text-left sm:gap-2.5 sm:px-1.5"
        >
          <JarvisMark className="h-7 w-7 shrink-0 sm:h-8 sm:w-8" />
          <div className="min-w-0">
            <div className="flex items-center gap-1.5 sm:gap-2">
              <span className="whitespace-nowrap text-[13px] font-semibold tracking-tight text-[var(--text-primary)] sm:text-base">
                MAX AI / JARVIS
              </span>
              <span className="inline-flex shrink-0 items-center rounded-full border border-[var(--border-subtle)] bg-[var(--bg-elevated)] px-2 py-0.5 font-mono text-xs font-medium text-[var(--text-secondary)] tabular-nums">
                {latestTag}
              </span>
            </div>
            <p className="hidden truncate text-xs text-[var(--text-muted)] sm:block">
              Android AI Assistant &amp; Automation Engine
            </p>
          </div>
        </a>

        <nav
          aria-label="Primary sections"
          className="hidden items-center gap-1 md:flex"
        >
          <a
            href="#downloads"
            className="interactive-link rounded-lg px-3 py-2 text-sm text-[var(--text-muted)] hover:bg-[var(--btn-secondary-bg)] hover:text-[var(--text-primary)]"
          >
            Downloads
          </a>
          <a
            href="#install-guide"
            className="interactive-link rounded-lg px-3 py-2 text-sm text-[var(--text-muted)] hover:bg-[var(--btn-secondary-bg)] hover:text-[var(--text-primary)]"
          >
            Install &amp; Signing
          </a>
          <a
            href="#capabilities"
            className="interactive-link rounded-lg px-3 py-2 text-sm text-[var(--text-muted)] hover:bg-[var(--btn-secondary-bg)] hover:text-[var(--text-primary)]"
          >
            Architecture
          </a>
          <a
            href="#releases"
            className="interactive-link rounded-lg px-3 py-2 text-sm text-[var(--text-muted)] hover:bg-[var(--btn-secondary-bg)] hover:text-[var(--text-primary)]"
          >
            Releases
          </a>
        </nav>

        <div className="flex shrink-0 items-center gap-2.5">
          <a
            href={GITHUB_REPO_URL}
            target="_blank"
            rel="noopener noreferrer"
            className="btn-tactile touch-target hidden items-center gap-1.5 rounded-xl border border-[var(--btn-secondary-border)] bg-[var(--btn-secondary-bg)] px-3.5 py-2 text-sm font-medium text-[var(--text-secondary)] hover:bg-[var(--btn-secondary-bg-hover)] hover:text-[var(--text-primary)] sm:inline-flex"
          >
            <span>GitHub</span>
            <ArrowUpRight className="h-4 w-4" aria-hidden="true" />
          </a>
          <a
            href="#downloads"
            className="btn-tactile touch-target inline-flex shrink-0 items-center gap-1.5 rounded-xl border border-[var(--btn-secondary-border)] bg-[var(--btn-secondary-bg)] px-3 py-2 text-xs font-medium text-[var(--text-primary)] hover:bg-[var(--btn-secondary-bg-hover)] sm:gap-2 sm:px-3.5 sm:text-sm"
          >
            <Download className="h-3.5 w-3.5 text-[var(--accent-link)] sm:h-4 sm:w-4" aria-hidden="true" />
            <span>Get APK</span>
          </a>
        </div>
      </div>
    </header>
  );
}
