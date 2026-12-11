import { ApiError } from "./errors";
export interface Principal {
  sub: string;
  jti: string;
  iat: number;
  exp: number;
}
// 72h covers a presentation token baked into the operator's own APK; revoke via REVOKED_JTIS.
export const MAX_TOKEN_SECONDS = 72 * 3600;
const encode = (b: Uint8Array) =>
  btoa(String.fromCharCode(...b))
    .replace(/=/g, "")
    .replace(/\+/g, "-")
    .replace(/\//g, "_");
const decode = (s: string) =>
  Uint8Array.from(atob(s.replace(/-/g, "+").replace(/_/g, "/")), (c) =>
    c.charCodeAt(0),
  );
const json = (x: unknown) =>
  encode(new TextEncoder().encode(JSON.stringify(x)));
function valid(c: Principal): boolean {
  return (
    !!c &&
    typeof c.sub === "string" &&
    /^[a-zA-Z0-9_-]{1,64}$/.test(c.sub) &&
    typeof c.jti === "string" &&
    /^[a-zA-Z0-9_-]{1,64}$/.test(c.jti) &&
    Number.isSafeInteger(c.iat) &&
    Number.isSafeInteger(c.exp) &&
    c.iat >= 0 &&
    c.exp > c.iat &&
    c.exp - c.iat <= MAX_TOKEN_SECONDS
  );
}
async function key(secret: string) {
  if (!secret || secret.length < 32)
    throw new ApiError(503, "SERVICE_UNAVAILABLE");
  return crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(secret),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign", "verify"],
  );
}
export async function signToken(
  claims: Principal,
  secret: string,
): Promise<string> {
  if (!valid(claims)) throw new Error("INVALID_TOKEN_CLAIMS");
  const value = json({ alg: "HS256", typ: "JWT" }) + "." + json(claims);
  return (
    value +
    "." +
    encode(
      new Uint8Array(
        await crypto.subtle.sign(
          "HMAC",
          await key(secret),
          new TextEncoder().encode(value),
        ),
      ),
    )
  );
}
export async function verifyDemoToken(
  token: string,
  secret: string,
  revoked = "",
  now = Math.floor(Date.now() / 1000),
): Promise<Principal> {
  const k = await key(secret);
  try {
    if (!token || token.length > 2048) throw new Error();
    const parts = token.split(".");
    if (parts.length !== 3 || parts.some((x) => !/^[A-Za-z0-9_-]+$/.test(x)))
      throw new Error();
    const header = JSON.parse(new TextDecoder().decode(decode(parts[0])));
    if (header.alg !== "HS256" || header.typ !== "JWT") throw new Error();
    if (
      !(await crypto.subtle.verify(
        "HMAC",
        k,
        decode(parts[2]),
        new TextEncoder().encode(parts[0] + "." + parts[1]),
      ))
    )
      throw new Error();
    const claims = JSON.parse(
      new TextDecoder().decode(decode(parts[1])),
    ) as Principal;
    if (!valid(claims) || claims.iat > now + 30) throw new Error();
    if (
      claims.exp <= now ||
      revoked
        .split(",")
        .map((x) => x.trim())
        .includes(claims.jti)
    )
      throw new ApiError(403, "ACCESS_EXPIRED");
    return {
      sub: claims.sub,
      jti: claims.jti,
      iat: claims.iat,
      exp: claims.exp,
    };
  } catch (e) {
    if (e instanceof ApiError) throw e;
    throw new ApiError(401, "ACCESS_REQUIRED");
  }
}
