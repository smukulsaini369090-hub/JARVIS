"use client";

import { useState } from "react";
import {
  AlertTriangle,
  CheckCircle2,
  KeyRound,
  RefreshCw,
  ShieldAlert,
  Smartphone,
} from "lucide-react";
import { handleRovingTabKey } from "@/lib/tabs";

export type InstallPathId = "fresh" | "legacy-upgrade" | "ota-upgrade";

interface InstallStateSwitcherProps {
  latestTag: string;
}

export function InstallStateSwitcher({ latestTag }: InstallStateSwitcherProps) {
  const [selectedPath, setSelectedPath] = useState<InstallPathId>("fresh");

  const paths: Array<{
    id: InstallPathId;
    label: string;
    noticeTone: "verified" | "warning";
    noticeTitle: string;
    noticeBody: string;
    steps: Array<{
      icon: typeof Smartphone;
      title: string;
      body: string;
    }>;
  }> = [
    {
      id: "fresh",
      label: "First-time install",
      noticeTone: "verified",
      noticeTitle: `Clean ${latestTag} setup with permanent OTA updates enabled`,
      noticeBody:
        "No older APK on your phone? Install directly—every release from v1.0.4 onward uses permanent signing cert 65bd8241... for direct in-app upgrades.",
      steps: [
        {
          icon: Smartphone,
          title: "1. Download & allow install",
          body: "Download arm64-v8a Release, tap the APK in your browser's Downloads, and enable Install unknown apps when Android prompts.",
        },
        {
          icon: KeyRound,
          title: "2. Enter your Gemini key",
          body: "Release APKs carry zero bundled keys (DEFAULT_GEMINI_KEY=\"\"). Add your own Gemini key in Onboarding or Settings.",
        },
        {
          icon: ShieldAlert,
          title: "3. Grant optional permissions",
          body: "Approve Microphone, Overlay, and AccessibilityService only for wake-word voice commands and hands-free UI control.",
        },
      ],
    },
    {
      id: "legacy-upgrade",
      label: "From v1.0.0 - v1.0.3",
      noticeTone: "warning",
      noticeTitle: `Uninstall v1.0.0 - v1.0.3 once before installing ${latestTag}`,
      noticeBody:
        "Pre-v1.0.4 CI builds used per-run debug certificates, causing Android to reject in-place overwrite with \"App not installed\". Remove the legacy APK once; v1.0.4+ updates cleanly in place.",
      steps: [
        {
          icon: AlertTriangle,
          title: "1. Uninstall older APK once",
          body: "Open Android Settings -> Apps -> MAX AI Assistant -> Uninstall (debug installs clear old ephemeral keys).",
        },
        {
          icon: Smartphone,
          title: `2. Install ${latestTag} arm64-v8a`,
          body: "Download the matching arm64-v8a Release build above and open it from your Downloads manager.",
        },
        {
          icon: KeyRound,
          title: "3. Restore Gemini key & permissions",
          body: "Re-enter your Gemini API key and re-enable Accessibility/Overlay access once—future v1.0.5+ builds preserve everything.",
        },
      ],
    },
    {
      id: "ota-upgrade",
      label: "From v1.0.4+",
      noticeTone: "verified",
      noticeTitle: "Direct in-place upgrade without uninstalling",
      noticeBody:
        "Your installed v1.0.4+ build shares permanent cert 65bd8241... with every newer release. Your encrypted SQLCipher history, notes, and Gemini key stay intact.",
      steps: [
        {
          icon: RefreshCw,
          title: "1. Update inside JARVIS or portal",
          body: "Use the in-app updater in Settings, or download the newer arm64-v8a Release APK directly from this page.",
        },
        {
          icon: CheckCircle2,
          title: "2. Signature pre-check passes",
          body: "JARVIS inspects package ID, version code, and cert parity before opening Android's Package Installer.",
        },
        {
          icon: KeyRound,
          title: "3. Launch immediately",
          body: "Open MAX AI Assistant after update—existing sessions, custom macros, and BYOK settings stay intact.",
        },
      ],
    },
  ];

  const active = paths.find((item) => item.id === selectedPath) ?? paths[0];
  const tabIds = paths.map((item) => `install-tab-${item.id}`);

  return (
    <div>
      <div className="flex flex-col gap-3 border-b border-[var(--border-subtle)] pb-4 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <p className="font-mono text-xs font-medium uppercase tracking-wider text-[var(--text-muted)]">
            Installation &amp; Upgrade Flow
          </p>
          <h2
            id="install-heading"
            className="mt-1.5 text-xl font-semibold tracking-tight text-[var(--text-primary)] sm:text-2xl"
          >
            Match steps to your device state
          </h2>
        </div>

        <div
          role="tablist"
          aria-label="Choose your current installation state"
          className="grid grid-cols-1 gap-2 sm:flex sm:flex-wrap"
        >
          {paths.map((item, index) => {
            const isSelected = item.id === active.id;
            return (
              <button
                key={item.id}
                type="button"
                role="tab"
                id={`install-tab-${item.id}`}
                aria-selected={isSelected}
                aria-controls={`install-panel-${item.id}`}
                tabIndex={isSelected ? 0 : -1}
                onClick={() => setSelectedPath(item.id)}
                onKeyDown={(event) =>
                  handleRovingTabKey(event, index, tabIds, (nextIdx) => {
                    const target = paths[nextIdx];
                    if (target) setSelectedPath(target.id);
                  })
                }
                className={`btn-tactile touch-target rounded-xl border px-3.5 py-2 text-xs font-medium ${
                  isSelected
                    ? "border-[var(--border-accent)] bg-[var(--bg-tint-accent)] text-[var(--text-primary)]"
                    : "border-[var(--border-subtle)] bg-[var(--bg-elevated)] text-[var(--text-muted)] hover:border-[var(--border-strong)] hover:text-[var(--text-primary)]"
                }`}
              >
                {item.label}
              </button>
            );
          })}
        </div>
      </div>

      <div
        role="tabpanel"
        id={`install-panel-${active.id}`}
        aria-labelledby={`install-tab-${active.id}`}
        className="mt-5"
      >
        <div
          className={`rounded-xl border p-4 sm:p-5 ${
            active.noticeTone === "warning"
              ? "border-[var(--border-warning)] bg-[var(--bg-tint-warning)]"
              : "border-[var(--border-verified)] bg-[var(--bg-tint-verified)]"
          }`}
        >
          <div className="flex items-start gap-3">
            {active.noticeTone === "warning" ? (
              <AlertTriangle
                className="mt-0.5 h-5 w-5 shrink-0 text-[var(--status-warning)]"
                aria-hidden="true"
              />
            ) : (
              <CheckCircle2
                className="mt-0.5 h-5 w-5 shrink-0 text-[var(--status-verified)]"
                aria-hidden="true"
              />
            )}
            <div className="min-w-0">
              <h3 className="text-base font-semibold text-[var(--text-primary)]">
                {active.noticeTitle}
              </h3>
              <p className="mt-1.5 max-w-[68ch] text-sm leading-relaxed text-[var(--text-secondary)]">
                {active.noticeBody}
              </p>
            </div>
          </div>
        </div>

        <div className="mt-5 grid grid-cols-1 gap-4 md:grid-cols-3">
          {active.steps.map((step) => {
            const Icon = step.icon;
            return (
              <div key={step.title} className="surface-elevated p-4 sm:p-5">
                <div className="flex items-center gap-2 text-sm font-semibold text-[var(--text-primary)]">
                  <Icon
                    className="h-4 w-4 shrink-0 text-[var(--text-secondary)]"
                    aria-hidden="true"
                  />
                  <span>{step.title}</span>
                </div>
                <p className="mt-2 text-sm leading-relaxed text-[var(--text-muted)]">
                  {step.body}
                </p>
              </div>
            );
          })}
        </div>
      </div>
    </div>
  );
}
