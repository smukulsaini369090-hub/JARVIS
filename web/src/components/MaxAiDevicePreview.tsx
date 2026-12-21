"use client";

import { useState } from "react";
import { Lock, Mic, Send, ShieldCheck } from "lucide-react";
import { handleRovingTabKey } from "@/lib/tabs";

type PreviewState = "idle" | "listening" | "responding";

const STATES: readonly { id: PreviewState; label: string }[] = [
  { id: "idle", label: "Idle" },
  { id: "listening", label: "Listening" },
  { id: "responding", label: "Responding" },
];

const WAVE_BARS = [28, 52, 82, 100, 74, 46, 26] as const;

export function MaxAiDevicePreview() {
  const [mode, setMode] = useState<PreviewState>("listening");
  const tabIds = STATES.map((s) => `preview-tab-${s.id}`);

  const isListening = mode === "listening";
  const isResponding = mode === "responding";

  return (
    <div className="mt-7 w-full max-w-[310px]">
      <div
        role="tablist"
        aria-label="Preview assistant state"
        className="mb-3 inline-flex rounded-full border border-[var(--border-subtle)] bg-[var(--bg-surface)] p-1"
      >
        {STATES.map((state, index) => {
          const selected = state.id === mode;
          return (
            <button
              key={state.id}
              id={tabIds[index]}
              type="button"
              role="tab"
              aria-selected={selected}
              tabIndex={selected ? 0 : -1}
              onClick={() => setMode(state.id)}
              onKeyDown={(event) =>
                handleRovingTabKey(event, index, tabIds, (nextIdx) => {
                  const target = STATES[nextIdx];
                  if (target) setMode(target.id);
                })
              }
              className={`btn-tactile rounded-full px-3 py-1.5 text-xs font-medium ${
                selected
                  ? "bg-[var(--bg-tint-accent)] text-[var(--text-primary)]"
                  : "text-[var(--text-muted)] hover:text-[var(--text-primary)]"
              }`}
            >
              {state.label}
            </button>
          );
        })}
      </div>

      {/* Pure CSS/SVG phone bezel — zero raster/video bloat */}
      <div
        className={`relative overflow-hidden rounded-[2rem] border bg-[var(--obsidian-950)] p-2.5 transition-colors duration-300 ${
          isListening
            ? "border-[var(--aurora-cyan)] shadow-[0_0_0_1px_rgba(34,211,238,0.28),0_18px_42px_-20px_rgba(34,211,238,0.38)]"
            : isResponding
              ? "border-[var(--aurora-blue)] shadow-[0_0_0_1px_rgba(59,130,246,0.28),0_18px_42px_-20px_rgba(59,130,246,0.36)]"
              : "border-[var(--border-strong)] shadow-[0_18px_40px_-22px_rgba(0,0,0,0.75)]"
        }`}
        aria-label={`Interactive MAX AI phone preview showing ${mode} state`}
      >
        <div className="flex flex-col rounded-[1.5rem] border border-white/10 bg-[var(--obsidian-900)] px-3.5 pb-3 pt-2.5 text-[var(--slate-50)]">
          {/* Dynamic pill header */}
          <div className="mx-auto flex h-7 items-center gap-2 rounded-full border border-white/12 bg-[var(--obsidian-950)] px-3">
            <span
              className={`h-2 w-2 rounded-full ${
                isListening
                  ? "aura-pulse bg-[var(--aurora-cyan)]"
                  : isResponding
                    ? "aura-pulse bg-[var(--aurora-blue)]"
                    : "bg-[var(--emerald-400)]"
              }`}
              aria-hidden="true"
            />
            <span className="font-mono text-xs font-medium tracking-tight text-[var(--slate-50)] tabular-nums">
              {isListening ? "Listening" : isResponding ? "Gemini BYOK" : "MAX AI"}
            </span>
            {isListening ? (
              <span className="ml-0.5 flex h-3.5 items-center gap-[2px]" aria-hidden="true">
                {WAVE_BARS.map((pct, i) => (
                  <span
                    key={i}
                    className="aura-pulse w-[2px] rounded-full bg-[var(--aurora-cyan)]"
                    style={{ height: `${Math.max(28, pct)}%` }}
                  />
                ))}
              </span>
            ) : null}
          </div>

          {/* Chat preview body */}
          <div className="mt-4 flex min-h-[154px] flex-col justify-end gap-2.5">
            <div className="self-end rounded-2xl rounded-tr-md bg-[var(--cobalt-600)] px-3 py-2 text-xs leading-snug text-[var(--paper-000)]">
              Turn on flashlight &amp; check battery
            </div>

            {isListening ? (
              <div className="flex items-center gap-2 rounded-2xl rounded-tl-md border border-white/10 bg-[var(--obsidian-850)] px-3 py-2 text-xs text-[var(--slate-300)]">
                <Mic className="h-3.5 w-3.5 shrink-0 text-[var(--aurora-cyan)]" aria-hidden="true" />
                <span>Listening — speak now...</span>
              </div>
            ) : isResponding ? (
              <div className="space-y-1.5 rounded-2xl rounded-tl-md border border-white/10 bg-[var(--obsidian-850)] px-3 py-2.5 text-xs leading-relaxed text-[var(--slate-300)]">
                <div className="flex items-center gap-1.5 font-mono text-xs text-[var(--emerald-400)]">
                  <ShieldCheck className="h-3 w-3 shrink-0" aria-hidden="true" />
                  <span>No Accessibility needed</span>
                </div>
                <p className="text-[var(--slate-50)]">
                  Flashlight enabled locally. Battery is at 84% (unplugged).
                </p>
              </div>
            ) : (
              <div className="flex items-center gap-1.5 px-1 text-xs text-[var(--slate-450)]">
                <Lock className="h-3 w-3 shrink-0" aria-hidden="true" />
                <span>SQLCipher encrypted • Offline Vosk ready</span>
              </div>
            )}
          </div>

          {/* Floating glass composer capsule */}
          <div className="mt-3 flex items-center justify-between gap-2 rounded-full border border-white/12 bg-[var(--obsidian-850)] px-3 py-2">
            <span className="truncate text-xs text-[var(--slate-450)]">
              {isListening ? "Hold or tap to stop..." : "Ask MAX AI or type /..."}
            </span>
            <span className="inline-flex h-6 w-6 shrink-0 items-center justify-center rounded-full bg-[var(--cobalt-600)] text-[var(--paper-000)]">
              {isListening ? (
                <Mic className="h-3 w-3" aria-hidden="true" />
              ) : (
                <Send className="h-3 w-3" aria-hidden="true" />
              )}
            </span>
          </div>
        </div>
      </div>
    </div>
  );
}
