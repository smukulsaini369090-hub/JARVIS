"use client";

import { useEffect, useId, useMemo, useRef, useState } from "react";
import { Check, Copy, Search, ShieldCheck, SlidersHorizontal, X } from "lucide-react";
import {
  COMMAND_FILTER_CHIPS,
  type PortalCommandItem,
  filterPortalCommands,
} from "@/lib/catalog";
import { handleRovingTabKey } from "@/lib/tabs";

export function CommandDirectory() {
  const [query, setQuery] = useState("");
  const [selectedChip, setSelectedChip] = useState("All");
  const [copiedPrompt, setCopiedPrompt] = useState<string | null>(null);
  const timerRef = useRef<ReturnType<typeof setTimeout> | null>(null);
  const searchInputRef = useRef<HTMLInputElement | null>(null);
  const searchInputId = useId();

  useEffect(() => {
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key !== "/" || event.ctrlKey || event.metaKey || event.altKey) return;
      const target = event.target as HTMLElement | null;
      const tag = target?.tagName?.toLowerCase();
      if (tag === "input" || tag === "textarea" || tag === "select" || target?.isContentEditable) {
        return;
      }
      event.preventDefault();
      searchInputRef.current?.focus();
    };
    window.addEventListener("keydown", onKeyDown);
    return () => {
      window.removeEventListener("keydown", onKeyDown);
      if (timerRef.current) clearTimeout(timerRef.current);
    };
  }, []);

  const filteredCategories = useMemo(
    () => filterPortalCommands(query, selectedChip),
    [query, selectedChip]
  );
  const totalMatchedCommands = useMemo(
    () => filteredCategories.reduce((sum, group) => sum + group.commands.length, 0),
    [filteredCategories]
  );

  const chipIds = useMemo(
    () =>
      COMMAND_FILTER_CHIPS.map(
        (label) => `cmd-chip-${label.toLowerCase().replace(/[^a-z0-9]+/g, "-")}`
      ),
    []
  );

  const handleCopyPrompt = async (prompt: string) => {
    try {
      await navigator.clipboard.writeText(prompt);
      setCopiedPrompt(prompt);
      if (timerRef.current) clearTimeout(timerRef.current);
      timerRef.current = setTimeout(() => setCopiedPrompt(null), 2000);
    } catch {
      setCopiedPrompt(null);
    }
  };

  return (
    <div className="space-y-6">
      <div className="surface-card p-4 sm:p-6">
        <div className="flex flex-col gap-4 md:flex-row md:items-center md:justify-between">
          <div className="relative flex-1">
            <label htmlFor={searchInputId} className="sr-only">
              Search voice and chat commands
            </label>
            <Search
              className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-[var(--text-subtle)]"
              aria-hidden="true"
            />
            <input
              ref={searchInputRef}
              id={searchInputId}
              type="text"
              role="searchbox"
              value={query}
              onChange={(event) => setQuery(event.target.value)}
              placeholder="Search commands..."
              className="touch-target w-full rounded-xl border border-[var(--btn-secondary-border)] bg-[var(--bg-elevated)] py-2.5 pl-10 pr-10 text-sm text-[var(--text-primary)] placeholder:text-[var(--text-subtle)] focus:border-[var(--accent-link)] focus:outline-none"
            />
            {query ? (
              <button
                type="button"
                onClick={() => setQuery("")}
                aria-label="Clear command search"
                className="touch-target absolute right-1.5 top-1/2 inline-flex h-9 w-9 -translate-y-1/2 items-center justify-center rounded-lg text-[var(--text-muted)] hover:text-[var(--text-primary)]"
              >
                <X className="h-4 w-4" aria-hidden="true" />
              </button>
            ) : null}
          </div>

          <div
            role="tablist"
            aria-label="Command categories"
            className="chip-scroller pb-1 md:pb-0"
          >
            {COMMAND_FILTER_CHIPS.map((chip, index) => {
              const selected = selectedChip === chip;
              return (
                <button
                  key={chip}
                  id={chipIds[index]}
                  type="button"
                  role="tab"
                  aria-selected={selected}
                  tabIndex={selected ? 0 : -1}
                  onClick={() => setSelectedChip(chip)}
                  onKeyDown={(event) =>
                    handleRovingTabKey(event, index, chipIds, (nextIdx) => {
                      const next = COMMAND_FILTER_CHIPS[nextIdx];
                      if (next) setSelectedChip(next);
                    })
                  }
                  className={`btn-tactile touch-target shrink-0 whitespace-nowrap rounded-full border px-3.5 py-2 text-xs font-medium sm:text-sm ${
                    selected
                      ? "border-[var(--accent-link)] bg-[var(--bg-tint-accent)] text-[var(--text-primary)]"
                      : "border-[var(--border-subtle)] bg-transparent text-[var(--text-muted)] hover:bg-[var(--btn-secondary-bg)] hover:text-[var(--text-primary)]"
                  }`}
                >
                  {chip}
                </button>
              );
            })}
          </div>
        </div>
        <p
          role="status"
          aria-live="polite"
          className="mt-3 font-mono text-xs text-[var(--text-muted)] tabular-nums"
        >
          {totalMatchedCommands}{" "}
          {totalMatchedCommands === 1 ? "command" : "commands"} shown
          {selectedChip !== "All" ? ` in ${selectedChip}` : ""}
        </p>
      </div>

      {filteredCategories.length === 0 ? (
        <div className="surface-card p-8 text-center">
          <p className="text-base font-medium text-[var(--text-primary)]">
            No built-in commands matched &ldquo;{query}&rdquo;
          </p>
          <p className="mt-1.5 text-sm text-[var(--text-muted)]">
            Try clearing filters, or teach MAX AI any multi-step tap sequence in Android via Settings → Command Library.
          </p>
          <button
            type="button"
            onClick={() => {
              setQuery("");
              setSelectedChip("All");
            }}
            className="btn-tactile touch-target mt-4 inline-flex items-center justify-center rounded-xl border border-[var(--btn-secondary-border)] bg-[var(--btn-secondary-bg)] px-4 py-2 text-sm font-medium text-[var(--text-primary)] hover:bg-[var(--btn-secondary-bg-hover)]"
          >
            Reset search &amp; filters
          </button>
        </div>
      ) : (
        <div className="space-y-8">
          {filteredCategories.map((group) => (
            <section key={group.category} className="space-y-3">
              <div className="flex flex-wrap items-baseline justify-between gap-2">
                <div>
                  <h2 className="text-lg font-semibold text-[var(--text-primary)]">
                    {group.category}
                  </h2>
                  <p className="text-sm text-[var(--text-muted)]">{group.summary}</p>
                </div>
                <span className="font-mono text-xs text-[var(--text-subtle)] tabular-nums">
                  {group.commands.length}{" "}
                  {group.commands.length === 1 ? "command" : "commands"}
                </span>
              </div>

              <div className="grid grid-cols-1 gap-3 md:grid-cols-2">
                {group.commands.map((item) => (
                  <CommandCard
                    key={item.prompt}
                    item={item}
                    copied={copiedPrompt === item.prompt}
                    onCopy={() => handleCopyPrompt(item.prompt)}
                  />
                ))}
              </div>
            </section>
          ))}
        </div>
      )}
    </div>
  );
}

function CommandCard({
  item,
  copied,
  onCopy,
}: {
  item: PortalCommandItem;
  copied: boolean;
  onCopy: () => void;
}) {
  const modeLabel = item.requiresAccessibility
    ? "Optional Accessibility"
    : item.requiresNotificationAccess
      ? "Notification Access"
      : "No Accessibility needed";

  const modeToneClass = item.requiresAccessibility
    ? "border-[var(--border-subtle)] bg-[var(--bg-elevated)] text-[var(--text-secondary)]"
    : item.requiresNotificationAccess
      ? "border-[var(--border-warning)] bg-[var(--bg-tint-warning)] text-[var(--status-warning)]"
      : "border-[var(--border-verified)] bg-[var(--bg-tint-verified)] text-[var(--status-verified)]";

  return (
    <article className="surface-card flex flex-col justify-between gap-4 p-4 sm:p-5">
      <div className="space-y-2.5">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <span
            className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-xs font-medium ${modeToneClass}`}
          >
            {item.requiresAccessibility ? (
              <SlidersHorizontal className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
            ) : (
              <ShieldCheck className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
            )}
            <span>{modeLabel}</span>
          </span>
        </div>

        <p className="text-base font-medium leading-snug text-[var(--text-primary)]">
          &ldquo;{item.prompt}&rdquo;
        </p>

        <p className="text-sm leading-relaxed text-[var(--text-muted)]">
          {item.note}
        </p>
      </div>

      <div className="flex items-center justify-end border-t border-[var(--border-subtle)] pt-3">
        <button
          type="button"
          onClick={onCopy}
          aria-label={`Copy command: ${item.prompt}`}
          className="btn-tactile touch-target inline-flex items-center gap-1.5 rounded-xl border border-[var(--btn-secondary-border)] bg-[var(--btn-secondary-bg)] px-3 py-2 text-xs font-medium text-[var(--text-primary)] hover:bg-[var(--btn-secondary-bg-hover)]"
        >
          {copied ? (
            <>
              <Check className="h-3.5 w-3.5 text-[var(--status-verified)]" aria-hidden="true" />
              <span>Copied</span>
            </>
          ) : (
            <>
              <Copy className="h-3.5 w-3.5 text-[var(--text-secondary)]" aria-hidden="true" />
              <span>Copy prompt</span>
            </>
          )}
        </button>
      </div>
    </article>
  );
}
