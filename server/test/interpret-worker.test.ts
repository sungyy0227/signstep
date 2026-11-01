import { env } from "cloudflare:workers";
import {
  createExecutionContext,
  waitOnExecutionContext,
} from "cloudflare:test";
import { afterEach, it, expect, vi } from "vitest";
import worker, { type Env } from "../src/index";
import { signToken } from "../src/access";
import { NOT_READ, interpretRequest, openai, signAnswer, submission, upstream } from "./helpers";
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
it("returns the sign meaning in the request language, then serves the same request from cache", async () => {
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
    status: "READ",
    koreanText: "본죽",
    meaning: "Bonjuk, a chain restaurant that serves Korean rice porridge.",
    terms: [
      { korean: "본", explanation: "Part of the brand name Bonjuk.", isName: true },
      { korean: "죽", explanation: "Rice porridge (juk).", isName: false },
    ],
    context: "The storefront looks like a small sit-down restaurant.",
    language: "en",
    interpretVersion: "sign-meaning-v1",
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
        openai(signAnswer({ korean_text: "CU" })),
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
it("rejects a client that sends a different interpreter version before any paid call", async () => {
  const spy = vi.spyOn(globalThis, "fetch");
  const r = await call(await authorized({ interpretVersion: "sign-meaning-v0" }));
  expect(r.status).toBe(409);
  expect(await r.json()).toEqual({
    error: { code: "INTERPRET_VERSION_MISMATCH", retryable: false },
  });
  expect(spy).not.toHaveBeenCalled();
});
it("rejects the previous shop-category request before any paid call", async () => {
  const spy = vi.spyOn(globalThis, "fetch");
  const form = new FormData();
  form.set("taxonomyVersion", "shop-taxonomy-v1");
  form.set("requestId", crypto.randomUUID());
  form.set("photo", (await interpretRequest().formData()).get("photo")!);
  const r = new Request("https://test/v1/signs/interpret", { method: "POST", body: form });
  r.headers.set("Authorization", await bearer());
  r.headers.set("X-Installation-Id", "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
  expect((await call(r)).status).toBe(400);
  expect(spy).not.toHaveBeenCalled();
});
it("the same request ID in another language is a conflict, never a second paid call", async () => {
  const spy = vi.spyOn(globalThis, "fetch").mockResolvedValue(Response.json(openai()));
  const sub = crypto.randomUUID();
  const id = crypto.randomUUID();
  expect((await call(await authorized({ requestId: id }, sub))).status).toBe(200);
  const other = await call(await authorized({ requestId: id, language: "ja" }, sub));
  expect(other.status).toBe(409);
  expect(await other.json()).toEqual({ error: { code: "IDEMPOTENCY_CONFLICT", retryable: false } });
  expect(spy).toHaveBeenCalledTimes(1);
});
it("counts safety attempts separately while unreadable signs are uncharged", async () => {
  vi.spyOn(globalThis, "fetch").mockImplementation(async (input) =>
    String(input).includes("openai")
      ? Response.json(openai(NOT_READ("UNREADABLE")))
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
