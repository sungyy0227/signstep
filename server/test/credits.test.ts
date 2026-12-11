import { runInDurableObject } from "cloudflare:test";
import { env } from "cloudflare:workers";
import { it, expect, vi, afterEach } from "vitest";
import { kstDay, nextKstMidnight } from "../src/kst";

const stub = () =>
  (env as any).QUOTA.get((env as any).QUOTA.idFromName(crypto.randomUUID()));
const now = Date.parse("2026-10-28T10:00:00Z");
const owner = "owner-a";
const request = (n = 0, time = now) => ({
  owner,
  route: "interpret",
  request: `r${n}`,
  holder: `h${n}`,
  now: time,
  demoEnabled: true,
});
afterEach(() => vi.useRealTimers());

it("KST day and next midnight cross at 15:00 UTC, including negative timestamps", () => {
  const midnight = Date.parse("2026-10-28T15:00:00Z");
  expect(kstDay(midnight)).toBe(kstDay(midnight - 1) + 1);
  expect(nextKstMidnight(midnight - 1)).toBe(midnight);
  expect(nextKstMidnight(midnight)).toBe(midnight + 86400000);
  expect(kstDay(-32400001)).toBe(-1);
});

it("three daily committed credits exhaust without creating a rejected hold", async () => {
  const s = stub();
  for (let i = 0; i < 3; i++) {
    expect(await s.hold(request(i))).toMatchObject({
      kind: "held",
      source: "daily",
      day: kstDay(now),
    });
    expect(await s.commit(request(i))).toEqual({ state: "committed" });
  }
  expect(await s.hold(request(3))).toMatchObject({
    kind: "exhausted",
    balance: { dailyFreeRemaining: 0 },
  });
  await s.grantReward(owner, "ad", "grant");
  expect(await s.hold(request(3))).toMatchObject({
    kind: "held",
    source: "reward-ad",
  });
});

it("free before ad before demo, reward grants are idempotent and owner scoped", async () => {
  const s = stub();
  expect(await s.grantReward(owner, "ad", "g1")).toEqual({ granted: true });
  expect(await s.grantReward(owner, "ad", "g1")).toEqual({ granted: false });
  expect(await s.grantReward(owner, "demo", "g1")).toEqual({ granted: false });
  expect(await s.grantReward("other", "ad", "g1")).toEqual({ granted: true });
  await s.grantReward(owner, "demo", "g2");
  for (let i = 0; i < 5; i++) {
    expect(await s.hold(request(i))).toMatchObject({
      kind: "held",
      source: i < 3 ? "daily" : i === 3 ? "reward-ad" : "reward-demo",
    });
    await s.commit(request(i));
  }
  expect(await s.balance(owner, now)).toMatchObject({
    dailyFreeRemaining: 0,
    dailyFreeLimit: 3,
    reward: { ad: 0, demo: 0 },
    resetsAt: nextKstMidnight(now),
  });
});

it("production cannot reserve demo credits", async () => {
  const s = stub();
  await s.grantReward(owner, "demo", "demo");
  for (let i = 0; i < 3; i++) await s.hold(request(i));
  expect(await s.hold({ ...request(3), demoEnabled: false })).toMatchObject({
    kind: "exhausted",
  });
  expect(await s.hold(request(3))).toMatchObject({
    kind: "held",
    source: "reward-demo",
  });
});

it("KST midnight restores only daily free and releasing yesterday cannot inflate today", async () => {
  const s = stub();
  const midnight = Date.parse("2026-10-28T15:00:00Z");
  await s.grantReward(owner, "demo", "g");
  const old = request(0, midnight - 10000);
  await s.hold(old);
  await s.hold(request(1, midnight + 1));
  expect(await s.release({ ...old, now: midnight + 1000 })).toEqual({
    state: "released",
  });
  expect(await s.balance(owner, midnight + 1000)).toMatchObject({
    dailyFreeRemaining: 2,
    reward: { demo: 1 },
  });
  expect(await s.balance(owner, midnight - 1)).toMatchObject({
    dailyFreeRemaining: 3,
  });
});

it("only holder transitions held once; committed is terminal", async () => {
  const s = stub();
  const r = request();
  await s.hold(r);
  expect(await s.hold({ ...r, holder: "other" })).toMatchObject({
    kind: "heldByOther",
  });
  expect(await s.commit({ ...r, holder: "other" })).toEqual({ state: "held" });
  expect(await s.release({ ...r, holder: "other" })).toEqual({ state: "held" });
  expect(await s.commit(r)).toEqual({ state: "committed" });
  expect(await s.release(r)).toEqual({ state: "committed" });
  expect(await s.hold({ ...r, holder: "other" })).toEqual({
    kind: "alreadyCommitted",
  });
  expect(await s.balance(owner, now)).toMatchObject({ dailyFreeRemaining: 2 });
});

it("released holds can be reheld with a new holder and day; stale holder cannot commit", async () => {
  const s = stub();
  const r = request();
  await s.hold(r);
  await s.release(r);
  await s.release(r);
  const again = { ...r, holder: "new", now: now + 86400000 };
  expect(await s.hold(again)).toMatchObject({
    kind: "held",
    day: kstDay(again.now),
  });
  expect(await s.commit({ ...r, now: again.now })).toEqual({ state: "held" });
  expect(await s.balance(owner, again.now)).toMatchObject({
    dailyFreeRemaining: 2,
  });
});

it("two-minute expiry refunds once and rejects late commit at the exact boundary", async () => {
  const s = stub();
  const r = request();
  await s.hold(r);
  expect(await s.commit({ ...r, now: now + 120000 })).toEqual({
    state: "expired",
  });
  expect(await s.release({ ...r, now: now + 120001 })).toEqual({
    state: "expired",
  });
  expect(await s.balance(owner, now + 120001)).toMatchObject({
    dailyFreeRemaining: 3,
  });
  expect(
    await s.hold({ ...r, holder: "fresh", now: now + 120001 }),
  ).toMatchObject({ kind: "held" });
  expect(await s.commit({ ...r, now: now + 120002 })).toEqual({
    state: "held",
  });
});

it("pending rewards are unavailable; release or expiry returns availability without duplication", async () => {
  const s = stub();
  for (let i = 0; i < 3; i++) {
    await s.hold(request(i));
    await s.commit(request(i));
  }
  await s.grantReward(owner, "ad", "g");
  await s.hold(request(3));
  expect(await s.balance(owner, now)).toMatchObject({ reward: { ad: 0 } });
  expect(await s.hold(request(4))).toMatchObject({ kind: "exhausted" });
  await s.release(request(3));
  expect(await s.balance(owner, now)).toMatchObject({ reward: { ad: 1 } });
  await s.hold(request(4));
  expect(await s.balance(owner, now + 120000)).toMatchObject({
    reward: { ad: 1 },
  });
});

it("concurrent reservations never overspend; route and owner namespaces stay separate", async () => {
  const s = stub();
  const results = await Promise.all(
    Array.from({ length: 12 }, (_, i) => s.hold(request(i))),
  );
  expect(results.filter((r) => r.kind === "held")).toHaveLength(3);
  expect(results.filter((r) => r.kind === "exhausted")).toHaveLength(9);
  expect(await s.balance(owner, now)).toMatchObject({ dailyFreeRemaining: 0 });
  expect(await s.hold({ ...request(), owner: "other" })).toMatchObject({
    kind: "held",
  });
  expect(await s.hold({ ...request(), route: "mission" })).toMatchObject({
    kind: "exhausted",
  });
});

it("alarm expires abandoned holds and prunes only daily rows older than eight days", async () => {
  const s = stub();
  // The alarm prunes against the real clock, so this hold must be recent too (a fixed date expired after 8 days).
  const current = Date.now();
  await s.hold(request(0, current));
  await runInDurableObject(s, async (_instance, ctx) => {
    const sql = ctx.storage.sql;
    const day = kstDay(current);
    sql.exec(
      "UPDATE credit_holds SET created=? WHERE owner=?",
      Date.now() - 120000,
      owner,
    );
    sql.exec(
      "INSERT INTO credit_daily(owner,day,used) VALUES(?,?,1)",
      "old",
      day - 9,
    );
    sql.exec(
      "INSERT INTO credit_daily(owner,day,used) VALUES(?,?,1)",
      "keep",
      day - 8,
    );
    await _instance.alarm();
    expect(
      sql.exec("SELECT state FROM credit_holds WHERE owner=?", owner).one()
        .state,
    ).toBe("expired");
    expect(
      sql
        .exec(
          "SELECT used FROM credit_daily WHERE owner=? AND day=?",
          owner,
          day,
        )
        .one().used,
    ).toBe(0);
    expect(
      sql.exec("SELECT * FROM credit_daily WHERE owner='old'").toArray(),
    ).toHaveLength(0);
    expect(
      sql.exec("SELECT * FROM credit_daily WHERE owner='keep'").toArray(),
    ).toHaveLength(1);
  });
});

it("same holder retry is idempotent and missing transitions do not allocate credit", async () => {
  const s = stub();
  const r = request();
  expect(await s.commit(r)).toEqual({ state: "missing" });
  expect(await s.release(r)).toEqual({ state: "missing" });
  await s.hold(r);
  await s.hold(r);
  expect(await s.balance(owner, now)).toMatchObject({ dailyFreeRemaining: 2 });
});
it("cross-midnight commit keeps the charge on the reservation day", async () => {
  const s = stub();
  const midnight = Date.parse("2026-10-28T15:00:00Z");
  const r = request(0, midnight - 10000);
  await s.hold(r);
  await s.commit({ ...r, now: midnight + 1000 });
  expect(await s.balance(owner, midnight + 1001)).toMatchObject({
    dailyFreeRemaining: 3,
  });
  expect(await s.balance(owner, midnight - 1)).toMatchObject({
    dailyFreeRemaining: 2,
  });
});
it("one reward credit is reserved only once under contention", async () => {
  const s = stub();
  for (let i = 0; i < 3; i++) {
    await s.hold(request(i));
    await s.commit(request(i));
  }
  await s.grantReward(owner, "ad", "reward");
  const results = await Promise.all(
    Array.from({ length: 8 }, (_, i) => s.hold(request(i + 3))),
  );
  expect(results.filter((r) => r.kind === "held")).toHaveLength(1);
  expect(await s.balance(owner, now)).toMatchObject({ reward: { ad: 0 } });
});
