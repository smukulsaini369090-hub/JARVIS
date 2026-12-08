import { metric } from "@vercel/functions";
import { revalidatePath } from "next/cache";
import { NextResponse } from "next/server";
import { verifyBearerToken } from "@/lib/revalidate-auth";

export async function POST(request: Request) {
  const startedAt = performance.now();
  const check = verifyBearerToken(
    request.headers.get("authorization"),
    process.env.REVALIDATE_SECRET
  );

  if (!check.configured) {
    metric("portal.revalidate", 1, { outcome: "unconfigured" });
    metric("portal.revalidate_duration_ms", performance.now() - startedAt, {
      outcome: "unconfigured",
    });
    return NextResponse.json(
      { ok: false, error: "Revalidation secret is not configured." },
      { status: 503 }
    );
  }

  if (!check.authorized) {
    metric("portal.revalidate", 1, { outcome: "unauthorized" });
    metric("portal.revalidate_duration_ms", performance.now() - startedAt, {
      outcome: "unauthorized",
    });
    return NextResponse.json(
      { ok: false, error: "Invalid credentials." },
      { status: 401 }
    );
  }

  revalidatePath("/");
  metric("portal.revalidate", 1, { outcome: "success" });
  metric("portal.revalidate_duration_ms", performance.now() - startedAt, {
    outcome: "success",
  });

  return NextResponse.json({
    ok: true,
    revalidatedAt: new Date().toISOString(),
  });
}
