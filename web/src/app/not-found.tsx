import Link from "next/link";
import { ArrowLeft } from "lucide-react";

export default function NotFound() {
  return (
    <main className="mx-auto flex min-h-screen max-w-2xl flex-col items-start justify-center px-6 py-16">
      <p className="font-mono text-xs uppercase tracking-wider text-[var(--cobalt-400)]">
        Page not found
      </p>
      <h1 className="mt-2 text-3xl font-semibold tracking-tight text-[var(--text-primary)]">
        We couldn&apos;t locate that route.
      </h1>
      <p className="mt-3 text-sm leading-relaxed text-[var(--text-muted)]">
        Return to the JARVIS download portal to pick a verified Android APK or inspect
        SHA-256 release hashes.
      </p>
      <Link
        href="/"
        className="interactive-control mt-6 inline-flex items-center gap-2 rounded-xl bg-[var(--btn-primary-bg)] px-4 py-2.5 text-sm font-semibold text-[var(--btn-primary-fg)] hover:bg-[var(--btn-primary-bg-hover)]"
      >
        <ArrowLeft className="h-4 w-4" aria-hidden="true" />
        <span>Back to download portal</span>
      </Link>
    </main>
  );
}
