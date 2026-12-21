"use client";

import { useState } from "react";
import type { OemGuide } from "@/lib/catalog";
import { handleRovingTabKey } from "@/lib/tabs";

interface OemGuidesSectionProps {
  guides: OemGuide[];
}

export function OemGuidesSection({ guides }: OemGuidesSectionProps) {
  const [selectedBrand, setSelectedBrand] = useState<string>("all");
  const chips = [
    { id: "all", label: "All brands" },
    ...guides.map((g) => ({
      id: g.id,
      label: g.brand.split(" (")[0] ?? g.brand,
    })),
  ];
  const chipIds = chips.map((c) => `oem-chip-${c.id}`);
  const visibleGuides =
    selectedBrand === "all"
      ? guides
      : guides.filter((g) => g.id === selectedBrand);

  return (
    <section
      id="oem-battery"
      aria-labelledby="oem-heading"
      className="scroll-mt-24 space-y-6"
    >
      <div className="max-w-2xl">
        <h2
          id="oem-heading"
          className="text-2xl font-semibold tracking-tight text-[var(--text-primary)]"
        >
          OEM Background &amp; Autostart Playbooks
        </h2>
        <p className="mt-2 text-sm leading-relaxed text-[var(--text-muted)]">
          If background wake-word listening pauses after screen lock, apply the exemption for your device brand below (MAX AI Settings also jumps directly to these screens).
        </p>
      </div>

      <div
        role="tablist"
        aria-label="Filter OEM setup guides by brand"
        className="chip-scroller pb-1"
      >
        {chips.map((chip, index) => {
          const selected = selectedBrand === chip.id;
          return (
            <button
              key={chip.id}
              id={chipIds[index]}
              type="button"
              role="tab"
              aria-selected={selected}
              tabIndex={selected ? 0 : -1}
              onClick={() => setSelectedBrand(chip.id)}
              onKeyDown={(event) =>
                handleRovingTabKey(event, index, chipIds, (nextIdx) => {
                  const target = chips[nextIdx];
                  if (target) setSelectedBrand(target.id);
                })
              }
              className={`btn-tactile touch-target shrink-0 whitespace-nowrap rounded-full border px-3.5 py-2 text-xs font-medium ${
                selected
                  ? "border-[var(--border-accent)] bg-[var(--bg-tint-accent)] text-[var(--text-primary)]"
                  : "border-[var(--border-subtle)] bg-[var(--bg-surface)] text-[var(--text-muted)] hover:border-[var(--border-strong)] hover:text-[var(--text-primary)]"
              }`}
            >
              {chip.label}
            </button>
          );
        })}
      </div>

      <div className="grid grid-cols-1 gap-4 md:grid-cols-2 lg:grid-cols-3">
        {visibleGuides.map((guide) => (
          <article
            key={guide.id}
            id={`oem-${guide.id}`}
            className="surface-card flex flex-col gap-4 p-5 sm:p-6"
          >
            <div>
              <h3 className="text-base font-semibold text-[var(--text-primary)]">
                {guide.brand}
              </h3>
              <p className="mt-1 text-xs leading-relaxed text-[var(--text-muted)]">
                {guide.marketNote}
              </p>
            </div>

            <ol className="space-y-2.5 text-sm text-[var(--text-secondary)]">
              {guide.steps.map((step, index) => (
                <li key={step} className="flex items-start gap-2.5">
                  <span className="mt-0.5 font-mono text-xs font-semibold text-[var(--accent-link)] tabular-nums">
                    {index + 1}.
                  </span>
                  <span className="leading-relaxed">{step}</span>
                </li>
              ))}
            </ol>
          </article>
        ))}
      </div>
    </section>
  );
}
