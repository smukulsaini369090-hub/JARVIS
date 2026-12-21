"use client";

import { useEffect, useId, useRef, useState } from "react";
import { AlertTriangle, Check, CheckCircle2, Copy, Terminal } from "lucide-react";
import { RELEASE_SIGNING_CERT_SHA256 } from "@/lib/releases";
import { handleRovingTabKey } from "@/lib/tabs";

interface VerificationTabsProps {
  apkFilename: string;
  expectedSha256?: string | null;
}

type PlatformTabId = "powershell" | "posix" | "apksigner";

export function VerificationTabs({ apkFilename, expectedSha256 = null }: VerificationTabsProps) {
  const [activeTab, setActiveTab] = useState<PlatformTabId>("powershell");
  const [copied, setCopied] = useState(false);
  const [userHash, setUserHash] = useState("");
  const hashInputId = useId();
  const timerRef = useRef<ReturnType<typeof setTimeout> | null>(null);

  const normalizedInput = userHash.trim().toLowerCase().replace(/\s+/g, "");
  const normalizedExpected = expectedSha256?.trim().toLowerCase() ?? null;
  const hashStatus: "empty" | "invalid" | "match" | "mismatch" =
    normalizedInput.length === 0
      ? "empty"
      : !/^[a-f0-9]{64}$/.test(normalizedInput)
        ? "invalid"
        : normalizedExpected && normalizedInput === normalizedExpected
          ? "match"
          : "mismatch";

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

        {normalizedExpected ? (
          <div className="mt-3.5 rounded-xl border border-[var(--border-subtle)] bg-[var(--bg-surface)] p-3.5">
            <label
              htmlFor={hashInputId}
              className="block text-xs font-medium text-[var(--text-secondary)]"
            >
              Compare your local SHA-256 output (100% client-side, never uploaded)
            </label>
            <input
              id={hashInputId}
              type="text"
              value={userHash}
              onChange={(event) => setUserHash(event.target.value)}
              spellCheck={false}
              autoComplete="off"
              placeholder="Paste 64-character SHA-256 hex digest..."
              className="touch-target mt-2 w-full rounded-lg border border-[var(--border-strong)] bg-[var(--bg-canvas)] px-3 py-2 font-mono text-xs text-[var(--text-primary)] placeholder:text-[var(--text-subtle)] focus:border-[var(--accent-link)] focus:outline-none"
            />
            {hashStatus !== "empty" ? (
              <p
                role="status"
                aria-live="polite"
                className={`mt-2 inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-xs font-medium ${
                  hashStatus === "match"
                    ? "border-[var(--border-verified)] bg-[var(--bg-tint-verified)] text-[var(--status-verified)]"
                    : hashStatus === "invalid"
                      ? "border-[var(--border-warning)] bg-[var(--bg-tint-warning)] text-[var(--status-warning)]"
                      : "border-[var(--status-danger)] bg-[var(--bg-tint-danger)] text-[var(--status-danger)]"
                }`}
              >
                {hashStatus === "match" ? (
                  <>
                    <CheckCircle2 className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                    <span>Exact match — APK digest verified.</span>
                  </>
                ) : hashStatus === "invalid" ? (
                  <>
                    <AlertTriangle className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                    <span>Enter all 64 hex characters (0-9, a-f).</span>
                  </>
                ) : (
                  <>
                    <AlertTriangle className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                    <span>Mismatch — do not install. Re-download the APK from above.</span>
                  </>
                )}
              </p>
            ) : null}
          </div>
        ) : null}
      </div>

      <span className="sr-only" aria-live="polite">
        {copied ? `Copied ${current.label} verification command.` : ""}
      </span>
    </div>
  );
}
