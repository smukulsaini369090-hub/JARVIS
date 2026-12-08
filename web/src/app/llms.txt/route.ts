import { buildPortalMarkdown } from "@/lib/portal-markdown";
import { fetchReleasesFeed } from "@/lib/releases";

export const revalidate = 300;

const SITE_URL =
  process.env.NEXT_PUBLIC_SITE_URL ?? "https://jarvis-maxai.vercel.app";

export async function GET() {
  const feed = await fetchReleasesFeed();
  const body = buildPortalMarkdown(feed, SITE_URL);

  return new Response(body, {
    status: 200,
    headers: {
      "Content-Type": "text/markdown; charset=utf-8",
      Vary: "Accept",
      "Cache-Control": "public, s-maxage=300, stale-while-revalidate=86400",
    },
  });
}
