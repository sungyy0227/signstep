import { env } from "cloudflare:workers";
import {
  createExecutionContext,
  waitOnExecutionContext,
  runInDurableObject,
} from "cloudflare:test";
import { it, expect } from "vitest";
import worker, { type Env } from "../src/index";
import { signToken } from "../src/access";
const bindings = env as unknown as Env;
async function client() {
  const sub = crypto.randomUUID(),
    installation = crypto.randomUUID(),
    now = Math.floor(Date.now() / 1000);
  const token = await signToken(
    { sub, jti: crypto.randomUUID(), iat: now, exp: now + 3600 },
    bindings.DEMO_SIGNING_KEY,
  );
  return async (path: string, body?: unknown, mode = "demo") => {
    const ctx = createExecutionContext();
    const response = await worker.fetch(
      new Request("https://test" + path, {
        method: path === "/v1/credits" ? "GET" : "POST",
        headers: {
          Authorization: "Bearer " + token,
          "X-Installation-Id": installation,
          "Content-Type": "application/json",
        },
        ...(body ? { body: JSON.stringify(body) } : {}),
      }),
      { ...bindings, ADS_MODE: mode },
      ctx,
    );
    await waitOnExecutionContext(ctx);
    return response;
  };
}
it("demo endpoints are absent in off/sdk modes", async () => {
  const c = await client();
  for (const mode of ["off", "sdk"])
    for (const path of ["start", "complete"])
      expect((await c("/v1/credits/ads/" + path, {}, mode)).status).toBe(404);
});
it("five seconds required, exactly one demo reward, duplicate completion same response", async () => {
  const c = await client();
  const start = await c("/v1/credits/ads/start");
  expect(start.status).toBe(200);
  const b = (await start.json()) as any;
  expect(b).toMatchObject({
    grantId: expect.any(String),
    minWatchSeconds: 5,
    demo: true,
  });
  expect(
    (await c("/v1/credits/ads/complete", { grantId: b.grantId })).status,
  ).toBe(409);
  const credits = bindings.QUOTA.get(bindings.QUOTA.idFromName("credits-v1"));
  await runInDurableObject(credits, async (_i, ctx) => {
    ctx.storage.sql.exec(
      "UPDATE ad_grants SET started=? WHERE grant=?",
      Date.now() - 5000,
      b.grantId,
    );
  });
  const done = await c("/v1/credits/ads/complete", { grantId: b.grantId });
  expect(done.status).toBe(200);
  expect(await done.json()).toEqual(
    await (await c("/v1/credits/ads/complete", { grantId: b.grantId })).json(),
  );
  expect(await (await c("/v1/credits")).json()).toMatchObject({
    rewardCredits: 1,
    adsMode: "demo",
  });
  expect(await (await c("/v1/credits", undefined, "off")).json()).toMatchObject(
    { rewardCredits: 0, adsMode: "off" },
  );
  const other = await client();
  expect(
    (await other("/v1/credits/ads/complete", { grantId: b.grantId })).status,
  ).toBe(404);
});
it("start alone grants nothing and retains only bounded incomplete grants", async () => {
  const c = await client();
  let first = "";
  for (let i = 0; i < 7; i++) {
    const response = await c("/v1/credits/ads/start");
    expect(response.status).toBe(200);
    const b = (await response.json()) as any;
    if (i === 0) first = b.grantId;
  }
  expect(await (await c("/v1/credits")).json()).toMatchObject({
    rewardCredits: 0,
  });
  expect((await c("/v1/credits/ads/complete", { grantId: first })).status).toBe(
    404,
  );
});
