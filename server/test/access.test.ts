import { it, expect } from "vitest";
import { signToken, verifyDemoToken } from "../src/access";
const key = "fixture-key-longer-than-thirty-two-characters";
const claims = { sub: "demo-device", jti: "token-1", iat: 1000, exp: 2000 };
it("accepts signed token", async () => {
  const token = await signToken(claims, key);
  expect(await verifyDemoToken(token, key, "", 1500)).toEqual(claims);
});
it("rejects altered sub", async () => {
  const token = await signToken(claims, key);
  const parts = token.split(".");
  parts[1] = btoa(JSON.stringify({ ...claims, sub: "spoofed" })).replace(
    /=/g,
    "",
  );
  await expect(verifyDemoToken(parts.join("."), key, "", 1500)).rejects.toThrow(
    "ACCESS_REQUIRED",
  );
});
it("rejects wrong signature", async () => {
  await expect(
    verifyDemoToken(await signToken(claims, key), key + "wrong", "", 1500),
  ).rejects.toThrow("ACCESS_REQUIRED");
});
it("rejects expired and revoked", async () => {
  const token = await signToken(claims, key);
  await expect(verifyDemoToken(token, key, "", 2000)).rejects.toThrow(
    "ACCESS_EXPIRED",
  );
  await expect(verifyDemoToken(token, key, "token-1", 1500)).rejects.toThrow(
    "ACCESS_EXPIRED",
  );
});
it("accepts a 72h presentation token", async () => {
  const long = { ...claims, exp: claims.iat + 72 * 3600 };
  const token = await signToken(long, key);
  expect(await verifyDemoToken(token, key, "", claims.iat + 71 * 3600)).toEqual(
    long,
  );
});
it("rejects more than 72h lifetime", async () => {
  await expect(
    signToken({ ...claims, exp: claims.iat + 72 * 3600 + 1 }, key),
  ).rejects.toThrow("INVALID_TOKEN_CLAIMS");
});
