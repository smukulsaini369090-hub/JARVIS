import type { Metadata, Viewport } from "next";
import { JetBrains_Mono, Plus_Jakarta_Sans } from "next/font/google";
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
  themeColor: "#05070b",
  colorScheme: "dark",
  width: "device-width",
  initialScale: 1,
};

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return (
    <html
      id="top"
      lang="en"
      className={`${plusJakarta.variable} ${jetbrainsMono.variable}`}
    >
      <body className="antialiased selection:bg-[var(--bg-tint-accent)] selection:text-[var(--text-primary)]">
        {children}
      </body>
    </html>
  );
}
