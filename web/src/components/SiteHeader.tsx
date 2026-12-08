import { ArrowUpRight, Download } from "lucide-react";
import { JarvisMark } from "@/components/JarvisMark";
import { GITHUB_REPO_URL } from "@/lib/releases";

interface SiteHeaderProps {
  latestTag: string;
}

export function SiteHeader({ latestTag }: SiteHeaderProps) {
  return (
    <header className="glass-bar sticky top-0 z-40">
      <div className="mx-auto flex max-w-6xl items-center justify-between gap-3 px-4 py-3 sm:px-6">
        <a
          href="#top"
          className="interactive-control inline-flex min-w-0 items-center gap-2.5 rounded-xl px-1.5 py-1 text-left"
        >
          <JarvisMark className="h-8 w-8 shrink-0" />
          <div className="min-w-0">
            <div className="flex items-center gap-2">
              <span className="truncate text-sm font-semibold tracking-tight text-[var(--text-primary)] sm:text-base">
                MAX AI / JARVIS
              </span>
              <span className="inline-flex shrink-0 items-center rounded-full border border-[var(--border-accent)] bg-[var(--bg-tint-accent)] px-2 py-0.5 font-mono text-[11px] font-medium text-[var(--cobalt-400)] tabular-nums">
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
            className="interactive-control rounded-lg px-3 py-2 text-sm text-[var(--text-muted)] hover:bg-[var(--btn-secondary-bg)] hover:text-[var(--text-primary)]"
          >
            Downloads
          </a>
          <a
            href="#install-guide"
            className="interactive-control rounded-lg px-3 py-2 text-sm text-[var(--text-muted)] hover:bg-[var(--btn-secondary-bg)] hover:text-[var(--text-primary)]"
          >
            Install &amp; Signing
          </a>
          <a
            href="#capabilities"
            className="interactive-control rounded-lg px-3 py-2 text-sm text-[var(--text-muted)] hover:bg-[var(--btn-secondary-bg)] hover:text-[var(--text-primary)]"
          >
            Architecture
          </a>
          <a
            href="#releases"
            className="interactive-control rounded-lg px-3 py-2 text-sm text-[var(--text-muted)] hover:bg-[var(--btn-secondary-bg)] hover:text-[var(--text-primary)]"
          >
            Releases
          </a>
        </nav>

        <div className="flex shrink-0 items-center gap-2">
          <a
            href={GITHUB_REPO_URL}
            target="_blank"
            rel="noopener noreferrer"
            className="interactive-control hidden items-center gap-1.5 rounded-xl border border-[var(--btn-secondary-border)] bg-[var(--btn-secondary-bg)] px-3.5 py-2 text-sm font-medium text-[var(--text-secondary)] hover:bg-[var(--btn-secondary-bg-hover)] hover:text-[var(--text-primary)] sm:inline-flex"
          >
            <span>GitHub</span>
            <ArrowUpRight className="h-4 w-4" aria-hidden="true" />
          </a>
          <a
            href="#downloads"
            className="interactive-control inline-flex items-center gap-2 rounded-xl bg-[var(--btn-primary-bg)] px-3.5 py-2.5 text-sm font-semibold text-[var(--btn-primary-fg)] hover:bg-[var(--btn-primary-bg-hover)]"
          >
            <Download className="h-4 w-4" aria-hidden="true" />
            <span>Get APK</span>
          </a>
        </div>
      </div>
    </header>
  );
}
