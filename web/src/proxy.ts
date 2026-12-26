import { type NextRequest, NextResponse } from "next/server";
import { prefersMarkdown, sanitizeMarkdownPath } from "@/lib/portal-markdown";

const SITE_URL =
  process.env.NEXT_PUBLIC_SITE_URL ?? "https://jarvis-maxai.vercel.app";

const KNOWN_PUBLIC_PATHS = new Set([
  "/",
  "/commands",
  "/guides",
  "/llms.txt",
  "/icon.svg",
  "/manifest.webmanifest",
  "/opengraph-image",
  "/robots.txt",
  "/sitemap.xml",
]);

export function proxy(request: NextRequest) {
  const { pathname } = request.nextUrl;
  const accept = request.headers.get("accept");

  if (pathname === "/") {
    if (prefersMarkdown(accept)) {
      const response = NextResponse.rewrite(new URL("/llms.txt", request.url));
      response.headers.set("Vary", "Accept");
      return response;
    }

    const response = NextResponse.next();
    response.headers.append("Vary", "Accept");
    return response;
  }

  if (!KNOWN_PUBLIC_PATHS.has(pathname) && prefersMarkdown(accept)) {
    const cleanBase = SITE_URL.replace(/\/+$/, "");
    const safePath = sanitizeMarkdownPath(pathname);
    const notFoundMarkdown = [
      "# 404 Not Found",
      "",
      `No resource exists at \`${safePath}\` on ${cleanBase}.`,
      "",
      `- Portal: ${cleanBase}/`,
      `- Agent Guide & APK Manifest: ${cleanBase}/llms.txt`,
      `- Sitemap: ${cleanBase}/sitemap.xml`,
      "",
    ].join("\n");

    return new NextResponse(notFoundMarkdown, {
      status: 404,
      headers: {
        "Content-Type": "text/markdown; charset=utf-8",
        Vary: "Accept",
      },
    });
  }

  return NextResponse.next();
}

export const config = {
  matcher: [
    "/((?!api|_next/static|_next/image|favicon.ico).*)",
  ],
};
