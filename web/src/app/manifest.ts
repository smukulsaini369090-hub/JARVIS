import type { MetadataRoute } from "next";
import { MAX_PALETTE } from "@/lib/tokens";

export default function manifest(): MetadataRoute.Manifest {
  return {
    name: "MAX AI / JARVIS Android Portal",
    short_name: "JARVIS APK",
    description:
      "Official download and SHA-256 verification portal for MAX AI / JARVIS Android releases.",
    start_url: "/",
    display: "standalone",
    background_color: MAX_PALETTE.obsidian950,
    theme_color: MAX_PALETTE.obsidian950,
    icons: [
      {
        src: "/icon.svg",
        sizes: "any",
        type: "image/svg+xml",
      },
    ],
  };
}
