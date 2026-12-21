import {
  Cpu,
  Layers,
  Lock,
  Mic,
  RefreshCw,
  ShieldCheck,
} from "lucide-react";

const CAPABILITIES = [
  {
    icon: Mic,
    tag: "Vosk 0.3.75",
    title: "Offline Wake Word & Voice",
    detail:
      "Detects spoken wake words directly on your phone without streaming background audio to external servers.",
  },
  {
    icon: Cpu,
    tag: "6-Tier Failover + LiteRT",
    title: "Resilient Multi-Key & Local AI",
    detail:
      "Routes direct commands locally, rotates primary/backup Gemini keys with cooldowns, fails over to PII-masked OpenAI-compatible APIs (SSE & JSON), and short-circuits offline to optional SHA-256 verified local models.",
  },
  {
    icon: Lock,
    tag: "SQLCipher + KeyStore",
    title: "Encrypted Local Memory",
    detail:
      "Protects chat history, notes, and credentials locally with SQLCipher, Android KeyStore, and Biometric vault gates.",
  },
  {
    icon: ShieldCheck,
    tag: "Play 0/6 Forbidden Perms",
    title: "Banking Halt & PII Masking",
    detail:
      "Optional Accessibility pauses inside banking apps, masks PII before secondary cloud fallback requests, and skips sensitive clips on Android 13+.",
  },
  {
    icon: Layers,
    tag: "API 29-37 • 16KB Aligned",
    title: "Compact Per-ABI APK Splits",
    detail:
      "Ships dedicated arm64-v8a and armeabi-v7a builds on Jetpack Compose, Navigation3, and ProfileInstaller.",
  },
  {
    icon: RefreshCw,
    tag: "Cert 65bd8241...",
    title: "Permanent OTA Guard",
    detail:
      "Inspects downloaded APKs for package ID, version code, and signing certificate match before opening Android Package Installer.",
  },
] as const;

export function CapabilitiesGrid() {
  return (
    <section
      id="capabilities"
      aria-labelledby="capabilities-heading"
      className="mx-auto max-w-6xl scroll-mt-24 px-4 py-12 sm:px-6 sm:py-16"
    >
      <div className="max-w-2xl">
        <p className="font-mono text-xs font-medium uppercase tracking-wider text-[var(--text-muted)]">
          Verified Native Architecture
        </p>
        <h2
          id="capabilities-heading"
          className="mt-2 text-2xl font-semibold tracking-tight text-[var(--text-primary)] sm:text-3xl"
        >
          Built natively in Kotlin, Compose, and C++ NDK
        </h2>
        <p className="mt-2.5 max-w-[60ch] text-base leading-relaxed text-[var(--text-muted)]">
          Every module below maps directly to the Android build configuration and
          prominent privacy declarations shipped in the repository.
        </p>
      </div>

      <div className="mt-8 grid grid-cols-1 gap-4 md:grid-cols-2 lg:grid-cols-3">
        {CAPABILITIES.map((item) => {
          const Icon = item.icon;
          return (
            <article
              key={item.title}
              className="surface-card flex flex-col justify-between p-5 sm:p-6"
            >
              <div>
                <div className="flex items-center justify-between gap-2.5">
                  <span className="inline-flex h-10 w-10 items-center justify-center rounded-xl border border-[var(--border-subtle)] bg-[var(--bg-elevated)] text-[var(--text-secondary)]">
                    <Icon className="h-5 w-5" aria-hidden="true" />
                  </span>
                  <span className="rounded-full border border-[var(--border-subtle)] bg-[var(--bg-elevated)] px-2.5 py-1 font-mono text-xs text-[var(--text-muted)]">
                    {item.tag}
                  </span>
                </div>
                <h3 className="mt-4 text-base font-semibold text-[var(--text-primary)]">
                  {item.title}
                </h3>
                <p className="mt-1.5 text-sm leading-relaxed text-[var(--text-muted)]">
                  {item.detail}
                </p>
              </div>
            </article>
          );
        })}
      </div>
    </section>
  );
}
