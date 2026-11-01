import { env } from "cloudflare:workers";
import {
  createExecutionContext,
  waitOnExecutionContext,
} from "cloudflare:test";
import { afterEach, it, expect, vi } from "vitest";
import worker, { type Env } from "../src/index";
import { signToken } from "../src/access";
import { submission, upstream } from "./helpers";
import configText from "../wrangler.jsonc?raw";
const bindings = env as unknown as Env;
afterEach(() => vi.restoreAllMocks());
async function call(r: Request, override: Partial<Env> = {}) {
  const ctx = createExecutionContext();
  const response = await worker.fetch(r, { ...bindings, ...override }, ctx);
  await waitOnExecutionContext(ctx);
  return response;
}
async function authorized(attemptId = crypto.randomUUID()) {
  const r = submission({ attemptId });
  r.headers.set("X-Installation-Id","aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
  const now = Math.floor(Date.now() / 1000);
  r.headers.set(
    "Authorization",
    "Bearer " +
      (await signToken(
        {
          sub: crypto.randomUUID(),
          jti: crypto.randomUUID(),
          iat: now,
          exp: now + 3600,
        },
        bindings.DEMO_SIGNING_KEY,
      )),
  );
  return r;
}
it("health contains only status and version", async () => {
  const r = await call(new Request("https://test/health"));
  expect(await r.json()).toEqual({ status: "ok", version: "0.1.0" });
  expect(r.headers.get("cache-control")).toBe("no-store");
});
it("rejects unauthenticated before reading body or calling JEV", async () => {
  const spy = vi.spyOn(globalThis, "fetch");
  const r = await call(submission());
  expect(r.status).toBe(401);
  expect(spy).not.toHaveBeenCalled();
});
it("rejects disabled service", async () => {
  expect(
    (await call(await authorized(), { SERVICE_ENABLED: "false" })).status,
  ).toBe(503);
});
it("deployment cannot reset operational revocation or enable state", () => {
  const config = JSON.parse(configText);
  expect(config.vars?.REVOKED_JTIS).toBeUndefined();
  expect(config.vars?.SERVICE_ENABLED).toBeUndefined();
});
it.each([429, 502])(
  "stored upstream %s errors cannot be retried under same ID",
  async (status) => {
    const spy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValue(
        new Response(null, { status, headers: { "Retry-After": "30" } }),
      );
    const request = await authorized();
    const repeat = request.clone();
    const first = await call(request);
    expect(await first.json()).toMatchObject({ error: { retryable: false } });
    expect(first.headers.get("Retry-After")).toBeNull();
    expect(await (await call(repeat)).json()).toMatchObject({
      error: { retryable: false },
    });
    expect(spy).toHaveBeenCalledTimes(1);
  },
);
it("worker completes then caches without a second JEV call or sensitive logs", async () => {
  const spy = vi
    .spyOn(globalThis, "fetch")
    .mockResolvedValue(Response.json(upstream()));
  const logs = vi.spyOn(console, "log").mockImplementation(() => {});
  const request = await authorized();
  const duplicate = request.clone();
  const r = await call(request);
  expect(r.status).toBe(200);
  expect(await r.json()).toMatchObject({
    verdict: "MATCH",
    reasonCode: "MATCHED",
    modelVersion: "jev-1.14.0",
  });
  const cached = await call(duplicate);
  expect(cached.headers.get("X-Result-Source")).toBe("cache");
  expect(spy).toHaveBeenCalledTimes(1);
  const text = JSON.stringify(logs.mock.calls);
  for (const secret of [
    "fixture-only",
    "fixture-signing",
    "data_base64",
    "Authorization",
    "state",
    "medicine",
    request.headers.get("Authorization")!,
  ])
    expect(text).not.toContain(secret);
});
it("caches upstream failures rather than duplicate billing", async () => {
  const spy = vi
    .spyOn(globalThis, "fetch")
    .mockResolvedValue(new Response("provider detail", { status: 402 }));
  const request = await authorized();
  const duplicate = request.clone();
  const first = await call(request);
  expect(first.status).toBe(503);
  expect(await first.json()).toEqual({
    error: { code: "BUDGET_EXHAUSTED", retryable: false },
  });
  const second = await call(duplicate);
  expect(second.headers.get("X-Result-Source")).toBe("cache");
  expect(spy).toHaveBeenCalledTimes(1);
});
