import Link from "next/link";
import { ArrowUpRight, Download } from "lucide-react";
import { JarvisMark } from "@/components/JarvisMark";
import { ThemeToggle } from "@/components/ThemeToggle";
import { GITHUB_REPO_URL } from "@/lib/releases";

export type PortalRoutePath = "/" | "/commands" | "/guides";

interface SiteHeaderProps {
  latestTag: string;
  currentPath?: PortalRoutePath;
}

const NAV_LINKS: Array<{ href: PortalRoutePath; label: string }> = [
  { href: "/", label: "Portal" },
  { href: "/commands", label: "Commands" },
  { href: "/guides", label: "Setup Guides" },
];

export function SiteHeader({ latestTag, currentPath = "/" }: SiteHeaderProps) {
  return (
    <header className="glass-bar sticky top-0 z-40">
      <div className="mx-auto flex max-w-6xl items-center justify-between gap-2 px-4 py-3 sm:gap-3 sm:px-6">
        <Link
          href="/"
          className="interactive-link touch-target inline-flex min-w-0 shrink items-center gap-2 rounded-xl px-1 py-1 text-left sm:gap-2.5 sm:px-1.5"
        >
          <JarvisMark className="h-7 w-7 shrink-0 sm:h-8 sm:w-8" />
          <div className="min-w-0">
            <div className="flex items-center gap-1.5 sm:gap-2">
              <span className="truncate whitespace-nowrap text-xs font-semibold tracking-tight text-[var(--text-primary)] sm:text-base">
                MAX AI / JARVIS
              </span>
              <span className="hidden shrink-0 items-center rounded-full border border-[var(--border-subtle)] bg-[var(--bg-elevated)] px-2 py-0.5 font-mono text-xs font-medium text-[var(--text-secondary)] tabular-nums sm:inline-flex">
                {latestTag}
              </span>
            </div>
            <p className="hidden truncate text-xs text-[var(--text-muted)] sm:block">
              Android AI Assistant &amp; Automation Engine
            </p>
          </div>
        </Link>

        <nav
          aria-label="Primary navigation"
          className="hidden items-center gap-1 md:flex"
        >
          {NAV_LINKS.map((item) => {
            const active = currentPath === item.href;
            return (
              <Link
                key={item.href}
                href={item.href}
                aria-current={active ? "page" : undefined}
                className={`interactive-link rounded-lg px-3 py-2 text-sm ${
                  active
                    ? "bg-[var(--btn-secondary-bg)] font-medium text-[var(--text-primary)]"
                    : "text-[var(--text-muted)] hover:bg-[var(--btn-secondary-bg)] hover:text-[var(--text-primary)]"
                }`}
              >
                {item.label}
              </Link>
            );
          })}
          <Link
            href="/#releases"
            className="interactive-link rounded-lg px-3 py-2 text-sm text-[var(--text-muted)] hover:bg-[var(--btn-secondary-bg)] hover:text-[var(--text-primary)]"
          >
            Releases
          </Link>
        </nav>

        <div className="flex shrink-0 items-center gap-2">
          <ThemeToggle />
          <a
            href={GITHUB_REPO_URL}
            target="_blank"
            rel="noopener noreferrer"
            className="btn-tactile touch-target hidden items-center gap-1.5 rounded-xl border border-[var(--btn-secondary-border)] bg-[var(--btn-secondary-bg)] px-3.5 py-2 text-sm font-medium text-[var(--text-secondary)] hover:bg-[var(--btn-secondary-bg-hover)] hover:text-[var(--text-primary)] sm:inline-flex"
          >
            <span>GitHub</span>
            <ArrowUpRight className="h-4 w-4" aria-hidden="true" />
          </a>
          <Link
            href="/#downloads"
            className="btn-tactile touch-target inline-flex shrink-0 items-center gap-1.5 whitespace-nowrap rounded-xl border border-[var(--btn-secondary-border)] bg-[var(--btn-secondary-bg)] px-2.5 py-2 text-xs font-medium text-[var(--text-primary)] hover:bg-[var(--btn-secondary-bg-hover)] sm:gap-2 sm:px-3.5 sm:text-sm"
          >
            <Download
              className="h-3.5 w-3.5 shrink-0 text-[var(--accent-link)] sm:h-4 sm:w-4"
              aria-hidden="true"
            />
            <span className="sm:hidden">APK</span>
            <span className="hidden sm:inline">Get APK</span>
          </Link>
        </div>
      </div>

      <nav
        aria-label="Mobile quick navigation"
        className="mx-auto flex max-w-6xl items-center gap-1.5 border-t border-[var(--border-subtle)] px-4 py-1.5 md:hidden"
      >
        {NAV_LINKS.map((item) => {
          const active = currentPath === item.href;
          return (
            <Link
              key={item.href}
              href={item.href}
              aria-current={active ? "page" : undefined}
              className={`touch-target inline-flex flex-1 items-center justify-center whitespace-nowrap rounded-lg px-2 py-2 text-xs font-medium transition-colors ${
                active
                  ? "bg-[var(--btn-secondary-bg)] text-[var(--text-primary)]"
                  : "text-[var(--text-muted)] hover:bg-[var(--btn-secondary-bg)] hover:text-[var(--text-primary)]"
              }`}
            >
              {item.href === "/guides" ? (
                <>
                  <span className="sm:hidden">Guides</span>
                  <span className="hidden sm:inline">{item.label}</span>
                </>
              ) : (
                item.label
              )}
            </Link>
          );
        })}
      </nav>
    </header>
  );
}
