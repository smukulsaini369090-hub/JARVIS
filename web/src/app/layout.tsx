import type { Metadata, Viewport } from "next";
import { JetBrains_Mono, Plus_Jakarta_Sans } from "next/font/google";
import { MAX_PALETTE, THEME_STORAGE_KEY } from "@/lib/tokens";
import "./globals.css";

const plusJakarta = Plus_Jakarta_Sans({
  subsets: ["latin"],
  variable: "--font-jakarta",
  display: "swap",
});

const jetbrainsMono = JetBrains_Mono({
  subsets: ["latin"],
  variable: "--font-jetbrains-mono",
  display: "swap",
});

const SITE_URL =
  process.env.NEXT_PUBLIC_SITE_URL ?? "https://jarvis-maxai.vercel.app";

export const metadata: Metadata = {
  metadataBase: new URL(SITE_URL),
  alternates: {
    canonical: "/",
  },
  title: "MAX AI / JARVIS — Official Android APK & Release Portal",
  description:
    "Download verified 16KB page-aligned MAX AI / JARVIS Android APKs directly from GitHub Releases with SHA-256 checksums, permanent OTA signing, and local-first AI architecture.",
  keywords: [
    "MAX AI Assistant",
    "JARVIS Android APK",
    "Android voice assistant",
    "offline wake word Vosk",
    "MediaPipe LiteRT Android",
  ],
  manifest: "/manifest.webmanifest",
  icons: {
    icon: [{ url: "/icon.svg", type: "image/svg+xml" }],
    shortcut: "/icon.svg",
    apple: "/icon.svg",
  },
  openGraph: {
    title: "MAX AI / JARVIS — Official Android APK & Release Portal",
    description:
      "Local-first Android AI voice assistant & Accessibility automation engine. Download verified arm64-v8a & armeabi-v7a APKs synced with GitHub Releases.",
    type: "website",
    url: "/",
  },
  twitter: {
    card: "summary_large_image",
    title: "MAX AI / JARVIS — Official Android APK Portal",
    description:
      "Download permanently signed MAX AI / JARVIS Android builds with SHA-256 verification.",
  },
};

export const viewport: Viewport = {
  themeColor: [
    { media: "(prefers-color-scheme: dark)", color: MAX_PALETTE.obsidian950 },
    { media: "(prefers-color-scheme: light)", color: MAX_PALETTE.paper050 },
  ],
  colorScheme: "dark light",
  width: "device-width",
  initialScale: 1,
};

const THEME_INIT_SCRIPT = `(function(){try{var k=${JSON.stringify(THEME_STORAGE_KEY)};var s=localStorage.getItem(k);var t=s==='light'||s==='dark'?s:(s==='system'&&window.matchMedia('(prefers-color-scheme: light)').matches?'light':'dark');document.documentElement.dataset.theme=t;}catch(e){document.documentElement.dataset.theme='dark';}})();`;

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return (
    <html
      id="top"
      lang="en"
      data-theme="dark"
      suppressHydrationWarning
      className={`${plusJakarta.variable} ${jetbrainsMono.variable}`}
    >
      <head>
        <script dangerouslySetInnerHTML={{ __html: THEME_INIT_SCRIPT }} />
      </head>
      <body className="antialiased selection:bg-[var(--bg-tint-accent)] selection:text-[var(--text-primary)]">
        {children}
      </body>
    </html>
  );
}
