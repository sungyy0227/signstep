import { env } from "cloudflare:workers";
import {
  createExecutionContext,
  waitOnExecutionContext,
  runInDurableObject,
} from "cloudflare:test";
import { it, expect, vi, afterEach } from "vitest";
import worker, { type Env } from "../src/index";
import { signToken } from "../src/access";
import { interpretRequest, openai, submission, upstream } from "./helpers";
const bindings = env as unknown as Env;
afterEach(() => vi.restoreAllMocks());
async function session() {
  const sub = crypto.randomUUID(),
    installation = crypto.randomUUID();
  const now = Math.floor(Date.now() / 1000);
  const token = await signToken(
    { sub, jti: crypto.randomUUID(), iat: now, exp: now + 3600 },
    bindings.DEMO_SIGNING_KEY,
  );
  const headers = {
    Authorization: "Bearer " + token,
    "X-Installation-Id": installation,
  };
  async function call(r: Request, h = headers, override: Partial<Env> = {}) {
    for (const [k, v] of Object.entries(h)) r.headers.set(k, v);
    const ctx = createExecutionContext();
    const res = await worker.fetch(r, { ...bindings, ...override }, ctx);
    await waitOnExecutionContext(ctx);
    return res;
  }
  const balance = async () =>
    (await (await call(new Request("https://test/v1/credits"))).json()) as any;
  const interpret = () =>
    call(interpretRequest({ requestId: crypto.randomUUID() }));
  return { call, balance, interpret, sub, headers };
}
it("requires a v4 installation header and exposes free balance", async () => {
  const s = await session();
  const r = interpretRequest();
  r.headers.set("Authorization", s.headers.Authorization);
  const ctx = createExecutionContext();
  expect((await worker.fetch(r, bindings, ctx)).status).toBe(400);
  expect(await s.balance()).toMatchObject({
    dailyFreeRemaining: 3,
    dailyFreeLimit: 3,
    rewardCredits: 0,
    adsMode: "off",
    resetsAt: expect.any(String),
  });
  const invalid = await s.call(interpretRequest(), {
    ...s.headers,
    "X-Installation-Id": "12345678-1234-1234-8234-123456789abc",
  });
  expect(invalid.status).toBe(400);
});
it("shares credits across routes, cache works at zero, exhausted leaves no attempt, grant permits same-ID retry", async () => {
  const spy = vi
    .spyOn(globalThis, "fetch")
    .mockImplementation(async (input) =>
      String(input).includes("openai")
        ? Response.json(openai())
        : Response.json(upstream()),
    );
  const s = await session();
  const first = interpretRequest({ requestId: crypto.randomUUID() }),
    repeat = first.clone();
  expect((await s.call(first)).status).toBe(200);
  await s.interpret();
  expect(await s.balance()).toMatchObject({ dailyFreeRemaining: 1 });
  expect(
    (await s.call(submission({ attemptId: crypto.randomUUID() }))).status,
  ).toBe(200);
  const blocked = interpretRequest({ requestId: crypto.randomUUID() }),
    retry = blocked.clone();
  expect((await s.call(blocked)).status).toBe(402);
  expect((await s.call(repeat)).headers.get("X-Result-Source")).toBe("cache");
  expect(spy).toHaveBeenCalledTimes(3);
  const bytes = new TextEncoder().encode(
    s.sub + ":" + s.headers["X-Installation-Id"],
  );
  const owner = Array.from(
    new Uint8Array(await crypto.subtle.digest("SHA-256", bytes)),
    (b) => b.toString(16).padStart(2, "0"),
  )
    .join("")
    .slice(0, 32);
  const credits = bindings.QUOTA.get(bindings.QUOTA.idFromName("credits-v1"));
  await credits.grantReward(owner, "ad", crypto.randomUUID());
  expect((await s.call(retry)).status).toBe(200);
  expect(spy).toHaveBeenCalledTimes(4);
  expect(await s.balance()).toMatchObject({
    dailyFreeRemaining: 0,
    rewardCredits: 0,
  });
});
it.each(["UNSUPPORTED", "INSUFFICIENT"])(
  "interpret %s does not consume credits",
  async (status) => {
    vi.spyOn(globalThis, "fetch").mockImplementation(async () =>
      Response.json(
        openai({ status, category_id: null, description_id: null }),
      ),
    );
    const s = await session();
    expect((await s.interpret()).status).toBe(200);
    expect(await s.balance()).toMatchObject({ dailyFreeRemaining: 3 });
  },
);
it.each(["MATCH", "NO_MATCH", "INSUFFICIENT"])(
  "mission %s consumes only normal verdict",
  async (verdict) => {
    const b = upstream(verdict);
    b.answers.verdict.probabilities = {
      MATCH: verdict === "MATCH" ? 0.95 : 0.02,
      NO_MATCH: verdict === "NO_MATCH" ? 0.95 : 0.02,
      INSUFFICIENT: verdict === "INSUFFICIENT" ? 0.96 : 0.03,
    };
    vi.spyOn(globalThis, "fetch").mockImplementation(async () =>
      Response.json(b),
    );
    const s = await session();
    expect(
      (await s.call(submission({ attemptId: crypto.randomUUID() }))).status,
    ).toBe(200);
    expect(await s.balance()).toMatchObject({
      dailyFreeRemaining: verdict === "INSUFFICIENT" ? 3 : 2,
    });
  },
);
it("upstream error is terminal, uncharged, and another installation has a separate allowance", async () => {
  vi.spyOn(globalThis, "fetch").mockImplementation(
    async () => new Response(null, { status: 502 }),
  );
  const s = await session();
  const r = interpretRequest(),
    dup = r.clone();
  expect((await s.call(r)).status).toBe(502);
  expect((await s.call(dup)).headers.get("X-Result-Source")).toBe("cache");
  expect(await s.balance()).toMatchObject({ dailyFreeRemaining: 3 });
  const other = await s.call(new Request("https://test/v1/credits"), {
    ...s.headers,
    "X-Installation-Id": crypto.randomUUID(),
  });
  expect(await other.json()).toMatchObject({ dailyFreeRemaining: 3 });
});

it("same request in flight runs provider once and retains the winning reservation", async () => {
  let started!: () => void, finish!: () => void;
  const entered = new Promise<void>((r) => (started = r)),
    gate = new Promise<void>((r) => (finish = r));
  const spy = vi.spyOn(globalThis, "fetch").mockImplementation(async () => {
    started();
    await gate;
    return Response.json(openai());
  });
  const s = await session(),
    r = interpretRequest(),
    dup = r.clone();
  const pending = s.call(r);
  await entered;
  expect((await s.call(dup)).status).toBe(409);
  expect(await s.balance()).toMatchObject({ dailyFreeRemaining: 2 });
  finish();
  expect((await pending).status).toBe(200);
  expect(spy).toHaveBeenCalledTimes(1);
  expect(await s.balance()).toMatchObject({ dailyFreeRemaining: 2 });
});
it("late successful provider response is cached without charging an expired reservation", async () => {
  const credits = bindings.QUOTA.get(bindings.QUOTA.idFromName("credits-v1"));
  vi.spyOn(globalThis, "fetch").mockImplementation(async () => {
    await runInDurableObject(credits, async (_instance, ctx) => {
      ctx.storage.sql.exec(
        "UPDATE credit_holds SET created=? WHERE state='held'",
        Date.now() - 120001,
      );
    });
    return Response.json(openai());
  });
  const s = await session(),
    r = interpretRequest(),
    dup = r.clone();
  expect((await s.call(r)).status).toBe(200);
  expect(await s.balance()).toMatchObject({ dailyFreeRemaining: 3 });
  expect((await s.call(dup)).headers.get("X-Result-Source")).toBe("cache");
});
it("safety rejection releases credit and the limit stays shared by subject across installations", async () => {
  const s = await session(),
    q = bindings.QUOTA.get(bindings.QUOTA.idFromName("interpret-v1"));
  for (let i = 0; i < 6; i++) {
    const r = {
      sub: s.sub,
      attemptId: crypto.randomUUID(),
      payloadHash: "test",
    };
    await q.reserve(r);
    await q.complete(r, { status: 200, body: {} });
  }
  const spy = vi.spyOn(globalThis, "fetch");
  const result = await s.call(interpretRequest(), {
    ...s.headers,
    "X-Installation-Id": crypto.randomUUID(),
  });
  expect(result.status).toBe(429);
  expect(spy).not.toHaveBeenCalled();
  expect(await s.balance()).toMatchObject({ dailyFreeRemaining: 3 });
});
it("low-confidence mission and provider timeout do not consume credits", async () => {
  const s = await session();
  vi.spyOn(globalThis, "fetch").mockImplementation(async () =>
    Response.json(upstream("MATCH", 0.6)),
  );
  const result = await s.call(submission());
  expect(await result.json()).toMatchObject({
    verdict: "INSUFFICIENT",
    reasonCode: "LOW_CONFIDENCE",
  });
  expect(await s.balance()).toMatchObject({ dailyFreeRemaining: 3 });
  vi.spyOn(globalThis, "fetch").mockRejectedValue(
    new DOMException("timeout", "TimeoutError"),
  );
  expect((await s.interpret()).status).not.toBe(200);
  expect(await s.balance()).toMatchObject({ dailyFreeRemaining: 3 });
});

it("preserves successful receipt even if ledger settlement RPC fails", async () => {
  const spy = vi
    .spyOn(globalThis, "fetch")
    .mockImplementation(async () => Response.json(openai()));
  const s = await session(),
    request = interpretRequest(),
    repeat = request.clone();
  const failing = {
    idFromName: bindings.QUOTA.idFromName.bind(bindings.QUOTA),
    get: (id: any) => {
      const stub = bindings.QUOTA.get(id);
      return new Proxy(stub, {
        get(target, key) {
          if (key === "commit")
            return async () => {
              throw new Error("settlement unavailable");
            };
          const value = Reflect.get(target, key, target);
          return typeof value === "function"
            ? (...args: unknown[]) => (target as any)[key](...args)
            : value;
        },
      });
    },
  } as Env["QUOTA"];
  expect((await s.call(request, s.headers, { QUOTA: failing })).status).toBe(
    503,
  );
  const cached = await s.call(repeat);
  expect(cached.status).toBe(200);
  expect(cached.headers.get("X-Result-Source")).toBe("cache");
  expect(spy).toHaveBeenCalledTimes(1);
});
