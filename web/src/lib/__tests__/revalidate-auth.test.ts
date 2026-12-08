import assert from "node:assert/strict";
import test from "node:test";
import { verifyBearerToken } from "../revalidate-auth.ts";

test("verifyBearerToken enforces secret configuration and constant-time Bearer equality", () => {
  assert.deepEqual(verifyBearerToken("Bearer anything", undefined), {
    authorized: false,
    configured: false,
  });
  assert.deepEqual(verifyBearerToken("Bearer anything", "   "), {
    authorized: false,
    configured: false,
  });

  assert.deepEqual(verifyBearerToken(null, "super-secret-value"), {
    authorized: false,
    configured: true,
  });
  assert.deepEqual(verifyBearerToken("Basic super-secret-value", "super-secret-value"), {
    authorized: false,
    configured: true,
  });
  assert.deepEqual(verifyBearerToken("Bearer wrong-secret", "super-secret-value"), {
    authorized: false,
    configured: true,
  });
  assert.deepEqual(verifyBearerToken("Bearer super-secret-value", "super-secret-value"), {
    authorized: true,
    configured: true,
  });
});
