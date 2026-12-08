import type { MetadataRoute } from "next";

export default function manifest(): MetadataRoute.Manifest {
  return {
    name: "MAX AI / JARVIS Android Portal",
    short_name: "JARVIS APK",
    description:
      "Official download and SHA-256 verification portal for MAX AI / JARVIS Android releases.",
    start_url: "/",
    display: "standalone",
    background_color: "#05070b",
    theme_color: "#05070b",
    icons: [
      {
        src: "/icon.svg",
        sizes: "any",
        type: "image/svg+xml",
      },
    ],
  };
}
