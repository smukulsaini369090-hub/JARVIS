"use client";

import { useEffect, useMemo, useRef, useState } from "react";
import { Check, ChevronDown, Copy, Download, QrCode, Smartphone } from "lucide-react";
import { buildQrSvgPath, encodeQrMatrix } from "@/lib/qr";
import { handleRovingTabKey } from "@/lib/tabs";
import { MAX_PALETTE } from "@/lib/tokens";

type QrTargetMode = "portal" | "apk";

interface PhoneTransferPanelProps {
  apkName: string;
  apkUrl: string;
  portalUrl: string;
  defaultOpen?: boolean;
}

export function PhoneTransferPanel({
  apkName,
  apkUrl,
  portalUrl,
  defaultOpen = false,
}: PhoneTransferPanelProps) {
  const [open, setOpen] = useState(defaultOpen);
  const [targetMode, setTargetMode] = useState<QrTargetMode>("apk");
  const [copiedUrl, setCopiedUrl] = useState(false);
  const copyTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);

  useEffect(() => {
    return () => {
      if (copyTimerRef.current) clearTimeout(copyTimerRef.current);
    };
  }, []);

  const targetUrl = targetMode === "apk" ? apkUrl : portalUrl;

  const { viewBoxSize, pathData } = useMemo(() => {
    const matrix = encodeQrMatrix(targetUrl);
    const quietZone = 4;
    return {
      viewBoxSize: matrix.size + quietZone * 2,
      pathData: buildQrSvgPath(matrix),
    };
  }, [targetUrl]);

  const tabIds = ["qr-tab-apk", "qr-tab-portal"] as const;

  const handleCopyUrl = async () => {
    try {
      await navigator.clipboard.writeText(targetUrl);
      setCopiedUrl(true);
      if (copyTimerRef.current) clearTimeout(copyTimerRef.current);
      copyTimerRef.current = setTimeout(() => setCopiedUrl(false), 2200);
    } catch {
      setCopiedUrl(false);
    }
  };

  const handleDownloadSvg = () => {
    const svgSource = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="-4 -4 ${viewBoxSize} ${viewBoxSize}" width="512" height="512" shape-rendering="crispEdges"><rect x="-4" y="-4" width="${viewBoxSize}" height="${viewBoxSize}" fill="${MAX_PALETTE.paper000}"/><path d="${pathData}" fill="${MAX_PALETTE.obsidian950}"/></svg>`;
    const blob = new Blob([svgSource], { type: "image/svg+xml;charset=utf-8" });
    const objectUrl = URL.createObjectURL(blob);
    const link = document.createElement("a");
    link.href = objectUrl;
    link.download = `${apkName.replace(/\.apk$/i, "")}-qr.svg`;
    document.body.appendChild(link);
    link.click();
    link.remove();
    setTimeout(() => URL.revokeObjectURL(objectUrl), 1000);
  };

  return (
    <div className="mt-3.5 border-t border-[var(--border-subtle)] pt-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <button
          type="button"
          aria-expanded={open}
          aria-controls="phone-transfer-qr-panel"
          onClick={() => setOpen((prev) => !prev)}
          className="btn-tactile touch-target inline-flex items-center gap-2 rounded-lg border border-[var(--border-subtle)] bg-[var(--bg-surface)] px-3 py-2 text-xs font-medium text-[var(--text-secondary)] hover:border-[var(--border-strong)] hover:text-[var(--text-primary)]"
        >
          <QrCode className="h-3.5 w-3.5 text-[var(--accent-link)]" aria-hidden="true" />
          <span>{open ? "Hide phone QR" : "Scan QR on phone"}</span>
          <ChevronDown
            className={`h-3.5 w-3.5 transition-transform duration-200 ${
              open ? "rotate-180" : ""
            }`}
            aria-hidden="true"
          />
        </button>

        <span className="hidden items-center gap-1.5 text-xs text-[var(--text-muted)] sm:inline-flex">
          <Smartphone className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
          <span>Viewing on desktop? Scan with phone camera</span>
        </span>
      </div>

      <div
        id="phone-transfer-qr-panel"
        data-open={open ? "true" : "false"}
        aria-hidden={!open}
        className="disclosure-region"
      >
        <div className="disclosure-inner">
          <div className="mt-3.5 flex flex-col gap-4 rounded-xl border border-[var(--border-subtle)] bg-[var(--bg-surface)] p-4 sm:flex-row sm:items-center">
            <div className="mx-auto shrink-0 rounded-2xl border border-[var(--border-strong)] bg-[var(--qr-pad-bg)] p-3 sm:mx-0">
              <svg
                viewBox={`-4 -4 ${viewBoxSize} ${viewBoxSize}`}
                className="h-36 w-36 sm:h-40 sm:w-40"
                role="img"
                aria-label={
                  targetMode === "apk"
                    ? `QR code to download ${apkName}`
                    : `QR code to open JARVIS portal on your phone`
                }
                shapeRendering="crispEdges"
              >
                <rect
                  x={-4}
                  y={-4}
                  width={viewBoxSize}
                  height={viewBoxSize}
                  fill="var(--qr-pad-bg)"
                />
                <path d={pathData} fill="var(--qr-module-fg)" />
              </svg>
            </div>

            <div className="min-w-0 flex-1 space-y-3">
              <div>
                <p className="text-sm font-semibold text-[var(--text-primary)]">
                  Send directly to your Android phone
                </p>
                <p className="mt-1 text-xs leading-relaxed text-[var(--text-muted)]">
                  Point your phone camera at this code to jump straight to the selected download without typing URLs or plugging in USB.
                </p>
              </div>

              <div
                role="tablist"
                aria-label="QR destination target"
                className="flex flex-wrap gap-2"
              >
                <button
                  type="button"
                  role="tab"
                  id={tabIds[0]}
                  aria-selected={targetMode === "apk"}
                  tabIndex={targetMode === "apk" ? 0 : -1}
                  onClick={() => {
                    setTargetMode("apk");
                    setCopiedUrl(false);
                  }}
                  onKeyDown={(e) =>
                    handleRovingTabKey(e, 0, tabIds, (next) => {
                      setTargetMode(next === 0 ? "apk" : "portal");
                      setCopiedUrl(false);
                    })
                  }
                  className={`btn-tactile touch-target rounded-lg border px-3 py-1.5 text-xs font-medium ${
                    targetMode === "apk"
                      ? "border-[var(--border-accent)] bg-[var(--bg-tint-accent)] text-[var(--text-primary)]"
                      : "border-[var(--border-subtle)] bg-[var(--bg-elevated)] text-[var(--text-muted)] hover:text-[var(--text-primary)]"
                  }`}
                >
                  Direct APK link
                </button>
                <button
                  type="button"
                  role="tab"
                  id={tabIds[1]}
                  aria-selected={targetMode === "portal"}
                  tabIndex={targetMode === "portal" ? 0 : -1}
                  onClick={() => {
                    setTargetMode("portal");
                    setCopiedUrl(false);
                  }}
                  onKeyDown={(e) =>
                    handleRovingTabKey(e, 1, tabIds, (next) => {
                      setTargetMode(next === 0 ? "apk" : "portal");
                      setCopiedUrl(false);
                    })
                  }
                  className={`btn-tactile touch-target rounded-lg border px-3 py-1.5 text-xs font-medium ${
                    targetMode === "portal"
                      ? "border-[var(--border-accent)] bg-[var(--bg-tint-accent)] text-[var(--text-primary)]"
                      : "border-[var(--border-subtle)] bg-[var(--bg-elevated)] text-[var(--text-muted)] hover:text-[var(--text-primary)]"
                  }`}
                >
                  Download portal
                </button>
              </div>

              <div className="flex flex-col gap-2 sm:flex-row sm:items-center">
                <code className="min-w-0 flex-1 truncate rounded-lg border border-[var(--border-subtle)] bg-[var(--bg-canvas)] px-3 py-2 font-mono text-xs text-[var(--text-secondary)]">
                  {targetUrl}
                </code>
                <div className="flex flex-wrap gap-2">
                  <button
                    type="button"
                    onClick={handleCopyUrl}
                    className="btn-tactile touch-target inline-flex shrink-0 items-center justify-center gap-1.5 rounded-lg border border-[var(--btn-secondary-border)] bg-[var(--btn-secondary-bg)] px-3 py-2 text-xs font-medium text-[var(--text-primary)] hover:bg-[var(--btn-secondary-bg-hover)]"
                  >
                    {copiedUrl ? (
                      <>
                        <Check
                          className="h-3.5 w-3.5 text-[var(--status-verified)]"
                          aria-hidden="true"
                        />
                        <span>Copied link</span>
                      </>
                    ) : (
                      <>
                        <Copy className="h-3.5 w-3.5" aria-hidden="true" />
                        <span>Copy link</span>
                      </>
                    )}
                  </button>
                  <button
                    type="button"
                    onClick={handleDownloadSvg}
                    className="btn-tactile touch-target inline-flex shrink-0 items-center justify-center gap-1.5 rounded-lg border border-[var(--border-subtle)] bg-[var(--bg-elevated)] px-3 py-2 text-xs font-medium text-[var(--text-secondary)] hover:border-[var(--border-strong)] hover:text-[var(--text-primary)]"
                  >
                    <Download className="h-3.5 w-3.5" aria-hidden="true" />
                    <span>Download QR SVG</span>
                  </button>
                </div>
              </div>
            </div>
          </div>
        </div>
      </div>

      <span className="sr-only" aria-live="polite">
        {copiedUrl ? "Copied QR target link to clipboard." : ""}
      </span>
    </div>
  );
}
