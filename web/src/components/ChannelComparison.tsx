import { CheckCircle2, ShieldCheck, Smartphone } from "lucide-react";

const COMPARISON_ROWS = [
  {
    feature: "Distribution",
    direct: "GitHub Releases / This Portal",
    play: "Google Play Store (AAB)",
  },
  {
    feature: "In-app OTA updates",
    direct: "Built-in pre-check (cert 65bd8241...)",
    play: "Managed by Google Play",
  },
  {
    feature: "Restricted phone / call perms",
    direct: "Direct dial / SMS when permitted",
    play: "0/6 forbidden perms • CallReceiver absent",
  },
  {
    feature: "Accessibility Service",
    direct: "Optional (API 13+ unlock guide)",
    play: "Optional (no Restricted Settings prompt)",
  },
  {
    feature: "Local security & privacy",
    direct: "SQLCipher + KeyStore + Banking Halt",
    play: "SQLCipher + KeyStore + Banking Halt",
  },
  {
    feature: "Runtime pricing",
    direct: "Free BYOK Gemini + On-demand Local",
    play: "Free BYOK Gemini + On-demand Local",
  },
] as const;

export function ChannelComparison() {
  return (
    <section
      id="channels"
      aria-labelledby="channel-compare-heading"
      className="mx-auto max-w-6xl scroll-mt-24 px-4 py-10 sm:px-6 sm:py-14"
    >
      <div className="max-w-2xl">
        <p className="font-mono text-xs font-medium uppercase tracking-wider text-[var(--text-muted)]">
          Distribution Channels
        </p>
        <h2
          id="channel-compare-heading"
          className="mt-2 text-2xl font-semibold tracking-tight text-[var(--text-primary)] sm:text-3xl"
        >
          Direct APK vs Google Play build
        </h2>
        <p className="mt-2 text-sm leading-relaxed text-[var(--text-muted)] sm:text-base">
          Both channels share the exact same encrypted local architecture and optional Accessibility core.
        </p>
      </div>

      <div className="surface-card mt-6 overflow-x-auto">
        <table className="w-full min-w-[560px] border-collapse text-left text-sm">
          <thead>
            <tr className="border-b border-[var(--border-subtle)] bg-[var(--bg-elevated)]">
              <th scope="col" className="px-5 py-3.5 text-xs font-semibold uppercase tracking-wider text-[var(--text-muted)]">
                Capability
              </th>
              <th scope="col" className="px-5 py-3.5 text-xs font-semibold text-[var(--text-primary)]">
                <span className="inline-flex items-center gap-1.5">
                  <Smartphone className="h-3.5 w-3.5 text-[var(--accent-link)]" aria-hidden="true" />
                  Direct APK (Portal)
                </span>
              </th>
              <th scope="col" className="px-5 py-3.5 text-xs font-semibold text-[var(--text-primary)]">
                <span className="inline-flex items-center gap-1.5">
                  <ShieldCheck className="h-3.5 w-3.5 text-[var(--status-verified)]" aria-hidden="true" />
                  Google Play Build
                </span>
              </th>
            </tr>
          </thead>
          <tbody className="divide-y divide-[var(--border-subtle)]">
            {COMPARISON_ROWS.map((row) => (
              <tr key={row.feature} className="transition-colors hover:bg-[var(--bg-elevated)]/60">
                <th scope="row" className="px-5 py-3.5 text-sm font-medium text-[var(--text-primary)]">
                  {row.feature}
                </th>
                <td className="px-5 py-3.5 text-sm text-[var(--text-secondary)]">
                  {row.direct}
                </td>
                <td className="px-5 py-3.5 text-sm text-[var(--text-secondary)]">
                  {row.feature === "Restricted phone / call perms" ? (
                    <span className="inline-flex items-center gap-1.5 rounded-full border border-[var(--border-verified)] bg-[var(--bg-tint-verified)] px-2.5 py-0.5 font-mono text-xs font-medium text-[var(--status-verified)]">
                      <CheckCircle2 className="h-3 w-3 shrink-0" aria-hidden="true" />
                      {row.play}
                    </span>
                  ) : (
                    row.play
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </section>
  );
}
