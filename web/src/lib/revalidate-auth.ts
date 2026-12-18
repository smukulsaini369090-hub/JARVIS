import { createHash, timingSafeEqual } from "node:crypto";

export const PORTAL_REVALIDATE_PATHS = [
  "/",
  "/commands",
  "/guides",
  "/llms.txt",
] as const;

/**
 * Verifies an HTTP Bearer token against an expected secret using SHA-256 + constant-time comparison.
 */
export function verifyBearerToken(
  authHeader: string | null | undefined,
  expectedSecret: string | undefined
): { authorized: boolean; configured: boolean } {
  const secret = expectedSecret?.trim() ?? "";
  if (!secret) {
    return { authorized: false, configured: false };
  }

  if (!authHeader || !authHeader.startsWith("Bearer ")) {
    return { authorized: false, configured: true };
  }

  const provided = authHeader.slice("Bearer ".length).trim();
  if (!provided) {
    return { authorized: false, configured: true };
  }

  const expectedDigest = createHash("sha256").update(secret, "utf8").digest();
  const providedDigest = createHash("sha256").update(provided, "utf8").digest();

  return {
    authorized: timingSafeEqual(expectedDigest, providedDigest),
    configured: true,
  };
}
