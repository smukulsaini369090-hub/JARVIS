"use client";

import { useEffect, useRef, useState } from "react";
import { Check, Copy, Terminal } from "lucide-react";
import { RELEASE_SIGNING_CERT_SHA256 } from "@/lib/releases";
import { handleRovingTabKey } from "@/lib/tabs";

interface VerificationTabsProps {
  apkFilename: string;
}

type PlatformTabId = "powershell" | "posix" | "apksigner";

export function VerificationTabs({ apkFilename }: VerificationTabsProps) {
  const [activeTab, setActiveTab] = useState<PlatformTabId>("powershell");
  const [copied, setCopied] = useState(false);
  const timerRef = useRef<ReturnType<typeof setTimeout> | null>(null);

  useEffect(() => {
    return () => {
      if (timerRef.current) clearTimeout(timerRef.current);
    };
  }, []);

  const tabs: Array<{
    id: PlatformTabId;
    label: string;
    summary: string;
    command: string;
  }> = [
    {
      id: "powershell",
      label: "PowerShell",
      summary:
        "Compare local APK SHA-256 on Windows before sideloading via USB or ADB.",
      command: `(Get-FileHash .\\${apkFilename} -Algorithm SHA256).Hash.ToLower()`,
    },
    {
      id: "posix",
      label: "macOS / Linux",
      summary:
        "Verify against the official SHA256SUMS.txt manifest published with every release.",
      command: `sha256sum -c SHA256SUMS.txt --ignore-missing`,
    },
    {
      id: "apksigner",
      label: "apksigner",
      summary: `Confirm Signer #1 certificate SHA-256 matches ${RELEASE_SIGNING_CERT_SHA256.slice(0, 12)}...`,
      command: `apksigner verify --print-certs ${apkFilename}`,
    },
  ];

  const current = tabs.find((tab) => tab.id === activeTab) ?? tabs[0];
  const tabIds = tabs.map((tab) => `verify-tab-${tab.id}`);

  const handleCopyCommand = async () => {
    try {
      await navigator.clipboard.writeText(current.command);
      setCopied(true);
      if (timerRef.current) clearTimeout(timerRef.current);
      timerRef.current = setTimeout(() => setCopied(false), 2000);
    } catch {
      setCopied(false);
    }
  };

  return (
    <div className="surface-elevated p-4 sm:p-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-2 text-sm font-semibold text-[var(--text-primary)]">
          <Terminal
            className="h-4 w-4 text-[var(--text-secondary)]"
            aria-hidden="true"
          />
          <span>Verify APK integrity locally</span>
        </div>

        <div
          role="tablist"
          aria-label="Verification tool selector"
          className="flex flex-wrap gap-2"
        >
          {tabs.map((tab, index) => {
            const selected = tab.id === activeTab;
            return (
              <button
                key={tab.id}
                type="button"
                role="tab"
                id={`verify-tab-${tab.id}`}
                aria-selected={selected}
                aria-controls={`verify-panel-${tab.id}`}
                tabIndex={selected ? 0 : -1}
                onClick={() => {
                  setActiveTab(tab.id);
                  setCopied(false);
                }}
                onKeyDown={(event) =>
                  handleRovingTabKey(event, index, tabIds, (nextIdx) => {
                    const nextTab = tabs[nextIdx];
                    if (nextTab) {
                      setActiveTab(nextTab.id);
                      setCopied(false);
                    }
                  })
                }
                className={`btn-tactile touch-target rounded-lg border px-3 py-2 text-xs font-medium ${
                  selected
                    ? "border-[var(--border-accent)] bg-[var(--bg-tint-accent)] text-[var(--text-primary)]"
                    : "border-[var(--border-subtle)] bg-[var(--bg-surface)] text-[var(--text-muted)] hover:border-[var(--border-strong)] hover:text-[var(--text-primary)]"
                }`}
              >
                {tab.label}
              </button>
            );
          })}
        </div>
      </div>

      <div
        role="tabpanel"
        id={`verify-panel-${current.id}`}
        aria-labelledby={`verify-tab-${current.id}`}
        className="mt-3.5"
      >
        <p className="text-xs leading-relaxed text-[var(--text-muted)]">
          {current.summary}
        </p>

        <div className="mt-2.5 flex flex-col gap-2.5 rounded-xl border border-[var(--border-subtle)] bg-[var(--bg-canvas)] p-3.5 sm:flex-row sm:items-center sm:justify-between">
          <pre className="min-w-0 overflow-x-auto font-mono text-xs text-[var(--text-secondary)]">
            <code>{current.command}</code>
          </pre>
          <button
            type="button"
            onClick={handleCopyCommand}
            className="btn-tactile touch-target inline-flex shrink-0 items-center justify-center gap-1.5 rounded-lg border border-[var(--btn-secondary-border)] bg-[var(--btn-secondary-bg)] px-3.5 py-2 text-xs font-medium text-[var(--text-primary)] hover:bg-[var(--btn-secondary-bg-hover)]"
          >
            {copied ? (
              <>
                <Check
                  className="h-3.5 w-3.5 text-[var(--status-verified)]"
                  aria-hidden="true"
                />
                <span>Copied</span>
              </>
            ) : (
              <>
                <Copy className="h-3.5 w-3.5" aria-hidden="true" />
                <span>Copy command</span>
              </>
            )}
          </button>
        </div>
      </div>

      <span className="sr-only" aria-live="polite">
        {copied ? `Copied ${current.label} verification command.` : ""}
      </span>
    </div>
  );
}
