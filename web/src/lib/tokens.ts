/**
 * Single-source-of-truth design tokens synced 1:1 with Android `MaxPalette` (`Color.kt`).
 * Zero raw hex literals are permitted outside this file and `globals.css`.
 */
export const MAX_PALETTE = {
  // Obsidian Dark Ramp
  obsidian950: "#05070B",
  obsidian900: "#0C1017",
  obsidian850: "#131922",
  obsidian800: "#1B232F",
  obsidian750: "#242E3D",
  obsidianCode: "#090D13",

  // Calibrated Daylight Light Ramp
  paper000: "#FFFFFF",
  paper050: "#F6F8FB",
  paper100: "#EDF1F6",
  paper200: "#E0E6EF",
  paper300: "#CBD4E1",
  paperCode: "#F9FAFC",

  // Ink Text Ramps (WCAG AA/AAA calibrated)
  slate50: "#F4F6FA",
  slate300: "#A9B6C9",
  slate450: "#8493A8",
  ink900: "#111827",
  ink700: "#334155",
  ink600: "#475569",

  // Restrained Cobalt Accent
  cobalt900: "#132642",
  cobalt800: "#1E40AF",
  cobalt700: "#1D4ED8",
  cobalt600: "#2563EB",
  cobalt400: "#60A5FA",
  cobalt100: "#DBEAFE",

  // Semantic Telemetry
  emerald400: "#34D399",
  emerald700: "#047857",
  emerald800: "#065F46",
  emerald900: "#0E2B23",
  emerald100: "#D1FAE5",

  amber400: "#FBBF24",
  amber700: "#B45309",
  amber800: "#92400E",
  amber900: "#33240C",
  amber100: "#FEF3C7",

  crimson400: "#F87171",
  crimson700: "#B91C1C",
  crimson900: "#351317",
  crimson100: "#FEE2E2",

  // Moment-Only Aurora Accents
  auroraCyan: "#22D3EE",
  auroraBlue: "#3B82F6",
  auroraIndigo: "#6366F1",
  auroraCoral: "#F43F5E",
} as const;

export const THEME_STORAGE_KEY = "jarvis-theme" as const;
export type MaxThemePreference = "dark" | "light" | "system";
