"use client";

import { useEffect, useSyncExternalStore } from "react";
import { Monitor, Moon, Sun } from "lucide-react";
import { type MaxThemePreference, THEME_STORAGE_KEY } from "@/lib/tokens";

const CYCLE_ORDER: readonly MaxThemePreference[] = ["dark", "light", "system"];
const THEME_CHANGE_EVENT = "jarvis-theme-change";

function applyThemePreference(pref: MaxThemePreference) {
  const root = document.documentElement;
  root.dataset.themeSwitching = "true";
  if (pref === "system") {
    const prefersLight = window.matchMedia("(prefers-color-scheme: light)").matches;
    root.dataset.theme = prefersLight ? "light" : "dark";
  } else {
    root.dataset.theme = pref;
  }
  window.requestAnimationFrame(() => {
    window.requestAnimationFrame(() => {
      delete root.dataset.themeSwitching;
    });
  });
}

function subscribeTheme(onStoreChange: () => void): () => void {
  const onStorage = (event: StorageEvent) => {
    if (event.key === null || event.key === THEME_STORAGE_KEY) {
      onStoreChange();
    }
  };
  const onLocal = () => onStoreChange();
  window.addEventListener("storage", onStorage);
  window.addEventListener(THEME_CHANGE_EVENT, onLocal);
  return () => {
    window.removeEventListener("storage", onStorage);
    window.removeEventListener(THEME_CHANGE_EVENT, onLocal);
  };
}

function getThemeSnapshot(): MaxThemePreference {
  try {
    const stored = localStorage.getItem(THEME_STORAGE_KEY);
    if (stored === "dark" || stored === "light" || stored === "system") {
      return stored;
    }
  } catch {
    // Storage unavailable; stay on dark default.
  }
  return "dark";
}

function getServerSnapshot(): MaxThemePreference {
  return "dark";
}

export function ThemeToggle() {
  const preference = useSyncExternalStore(
    subscribeTheme,
    getThemeSnapshot,
    getServerSnapshot
  );

  useEffect(() => {
    applyThemePreference(preference);
    if (preference !== "system") return;
    const mql = window.matchMedia("(prefers-color-scheme: light)");
    const onChange = () => applyThemePreference("system");
    mql.addEventListener("change", onChange);
    return () => mql.removeEventListener("change", onChange);
  }, [preference]);

  const handleSelect = (next: MaxThemePreference) => {
    try {
      localStorage.setItem(THEME_STORAGE_KEY, next);
    } catch {
      // Ignore storage quota / private mode failures.
    }
    applyThemePreference(next);
    window.dispatchEvent(new Event(THEME_CHANGE_EVENT));
  };

  const handleCycle = () => {
    const idx = CYCLE_ORDER.indexOf(preference);
    const next = CYCLE_ORDER[(idx + 1) % CYCLE_ORDER.length];
    handleSelect(next);
  };

  const label =
    preference === "dark"
      ? "Theme: OLED dark (switch to Daylight)"
      : preference === "light"
        ? "Theme: Daylight (switch to Match system)"
        : "Theme: Match system (switch to OLED dark)";

  return (
    <div className="flex items-center">
      {/* Compact single cycle button for mobile/narrow header */}
      <button
        type="button"
        onClick={handleCycle}
        aria-label={label}
        title={label}
        className="btn-tactile touch-target inline-flex h-10 w-10 items-center justify-center rounded-xl border border-[var(--btn-secondary-border)] bg-[var(--btn-secondary-bg)] text-[var(--text-secondary)] hover:bg-[var(--btn-secondary-bg-hover)] hover:text-[var(--text-primary)] lg:hidden"
      >
        {preference === "dark" ? (
          <Moon className="h-4 w-4" aria-hidden="true" />
        ) : preference === "light" ? (
          <Sun className="h-4 w-4" aria-hidden="true" />
        ) : (
          <Monitor className="h-4 w-4" aria-hidden="true" />
        )}
      </button>

      {/* Segmented 3-way control on wide desktop */}
      <div
        role="radiogroup"
        aria-label="Color theme"
        className="hidden items-center gap-0.5 rounded-xl border border-[var(--border-subtle)] bg-[var(--bg-elevated)] p-0.5 lg:inline-flex"
      >
        {(
          [
            { id: "dark", title: "OLED dark", Icon: Moon },
            { id: "light", title: "Daylight", Icon: Sun },
            { id: "system", title: "Match system", Icon: Monitor },
          ] as const
        ).map(({ id, title, Icon }) => {
          const active = preference === id;
          return (
            <button
              key={id}
              type="button"
              role="radio"
              aria-checked={active}
              aria-label={title}
              title={title}
              onClick={() => handleSelect(id)}
              className={`btn-tactile relative z-10 inline-flex h-8 w-8 cursor-pointer items-center justify-center rounded-[0.5625rem] ${
                active
                  ? "bg-[var(--bg-surface)] text-[var(--text-primary)] shadow-[var(--card-shadow)]"
                  : "text-[var(--text-muted)] hover:text-[var(--text-primary)]"
              }`}
            >
              <Icon className="h-3.5 w-3.5" aria-hidden="true" />
            </button>
          );
        })}
      </div>
    </div>
  );
}
