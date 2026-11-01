import { env } from "cloudflare:workers";
import {
  createExecutionContext,
  waitOnExecutionContext,
} from "cloudflare:test";
import { afterEach, it, expect, vi } from "vitest";
import worker, { type Env } from "../src/index";
import { signToken } from "../src/access";
import { interpretRequest, openai, submission, upstream } from "./helpers";
const bindings = env as unknown as Env;
afterEach(() => vi.restoreAllMocks());
async function call(r: Request, override: Partial<Env> = {}) {
  const ctx = createExecutionContext();
  const response = await worker.fetch(r, { ...bindings, ...override }, ctx);
  await waitOnExecutionContext(ctx);
  return response;
}
async function bearer(sub = crypto.randomUUID()) {
  const now = Math.floor(Date.now() / 1000);
  return (
    "Bearer " +
    (await signToken(
      { sub, jti: crypto.randomUUID(), iat: now, exp: now + 3600 },
      bindings.DEMO_SIGNING_KEY,
    ))
  );
}
async function authorized(fields: Record<string, string> = {}, sub?: string) {
  const r = interpretRequest({ requestId: crypto.randomUUID(), ...fields });
  r.headers.set("Authorization", await bearer(sub));
  r.headers.set("X-Installation-Id","aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
  return r;
}
it("rejects unauthenticated before calling OpenAI", async () => {
  const spy = vi.spyOn(globalThis, "fetch");
  expect((await call(interpretRequest())).status).toBe(401);
  expect(spy).not.toHaveBeenCalled();
});
it("is unavailable without the OpenAI key", async () => {
  expect(
    (await call(await authorized(), { OPENAI_API_KEY: "" })).status,
  ).toBe(503);
});
it("returns category and description IDs, then serves the same request from cache", async () => {
  const spy = vi
    .spyOn(globalThis, "fetch")
    .mockResolvedValue(Response.json(openai()));
  const logs = vi.spyOn(console, "log").mockImplementation(() => {});
  const request = await authorized();
  const duplicate = request.clone();
  const r = await call(request);
  expect(r.status).toBe(200);
  const body = await r.json();
  expect(body).toEqual({
    requestId: expect.any(String),
    status: "IDENTIFIED",
    categoryId: "RESTAURANT",
    descriptionId: "KOREAN_PORRIDGE",
    descriptionLevel: "SPECIFIC",
    taxonomyVersion: "shop-taxonomy-v1",
    modelVersion: "gpt-6.1-terra",
  });
  const cached = await call(duplicate);
  expect(cached.headers.get("X-Result-Source")).toBe("cache");
  expect(await cached.json()).toEqual(body);
  expect(spy).toHaveBeenCalledTimes(1);
  const text = JSON.stringify(logs.mock.calls);
  for (const secret of [
    "fixture-openai",
    "base64",
    "Authorization",
    request.headers.get("Authorization")!,
  ])
    expect(text).not.toContain(secret);
});
it("stores an invalid model answer as an error receipt; the same ID is not billed again", async () => {
  const spy = vi
    .spyOn(globalThis, "fetch")
    .mockResolvedValue(
      Response.json(
        openai({ status: "IDENTIFIED", category_id: "CAFE", description_id: "KOREAN_BBQ" }),
      ),
    );
  const request = await authorized();
  const duplicate = request.clone();
  const first = await call(request);
  expect(first.status).toBe(502);
  expect(await first.json()).toEqual({
    error: { code: "INVALID_UPSTREAM_RESPONSE", retryable: false },
  });
  expect((await call(duplicate)).headers.get("X-Result-Source")).toBe("cache");
  expect(spy).toHaveBeenCalledTimes(1);
});
it("rejects a client that sends a different taxonomy version before any paid call", async () => {
  const spy = vi.spyOn(globalThis, "fetch");
  const r = await call(await authorized({ taxonomyVersion: "shop-taxonomy-v0" }));
  expect(r.status).toBe(409);
  expect(await r.json()).toEqual({
    error: { code: "TAXONOMY_VERSION_MISMATCH", retryable: false },
  });
  expect(spy).not.toHaveBeenCalled();
});
it("counts safety attempts separately while insufficient interpretations are uncharged", async () => {
  vi.spyOn(globalThis, "fetch").mockImplementation(async (input) =>
    String(input).includes("openai")
      ? Response.json(openai({status:"INSUFFICIENT",category_id:null,description_id:null}))
      : Response.json(upstream()),
  );
  const sub = crypto.randomUUID();
  for (let i = 0; i < 6; i++)
    expect((await call(await authorized({}, sub))).status).toBe(200);
  expect((await call(await authorized({}, sub))).status).toBe(429);
  const mission = submission({ attemptId: crypto.randomUUID() });
  mission.headers.set("Authorization", await bearer(sub));
  mission.headers.set("X-Installation-Id","aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
  expect((await call(mission)).status).toBe(200);
});
