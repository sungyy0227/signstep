import { env } from "cloudflare:workers";
import { it, expect } from "vitest";
const stub = () =>
  (env as any).QUOTA.get((env as any).QUOTA.idFromName(crypto.randomUUID()));
const req = (n = 0, sub = "a", now = 1000000) => ({
  sub,
  attemptId: `id-${n}`,
  payloadHash: "abc",
  now,
});
it("reserves, blocks active duplicate, caches complete, rejects conflict", async () => {
  const s = stub();
  expect(await s.reserve(req())).toMatchObject({ kind: "reserved" });
  expect(await s.reserve(req())).toMatchObject({ kind: "inProgress" });
  await s.complete(req(), { status: 200, body: { verdict: "MATCH" } });
  expect(await s.reserve(req())).toMatchObject({
    kind: "cached",
    receipt: { status: 200 },
  });
  expect(await s.reserve({ ...req(), payloadHash: "changed" })).toMatchObject({
    kind: "conflict",
  });
});
it("atomic concurrency limit 3", async () => {
  const s = stub();
  const r = await Promise.all(
    Array.from({ length: 8 }, (_, i) => s.reserve(req(i, `s${i}`))),
  );
  expect(r.filter((x) => x.kind === "reserved")).toHaveLength(3);
  expect(r.filter((x) => x.kind === "limited")).toHaveLength(5);
});
it("limits minute to six and next minute resumes", async () => {
  const s = stub();
  for (let i = 0; i < 6; i++) {
    expect(await s.reserve(req(i))).toMatchObject({ kind: "reserved" });
    await s.complete(req(i), { status: 200, body: {} });
  }
  expect(await s.reserve(req(6))).toMatchObject({ kind: "limited" });
  expect(await s.reserve(req(7, "a", 1060000))).toMatchObject({
    kind: "reserved",
  });
});
it("uncertain calls never reinvoke and free expired lease", async () => {
  const s = stub();
  await s.reserve(req());
  expect(await s.reserve({ ...req(), now: 1040000 })).toMatchObject({
    kind: "unrecoverable",
  });
  expect(await s.reserve(req(1, "a", 1040000))).toMatchObject({
    kind: "reserved",
  });
});
it("limits subject day and resets KST day", async () => {
  const s = stub();
  for (let i = 0; i < 100; i++) {
    const r = req(i, "a", 1000000 + i * 60000);
    expect(await s.reserve(r)).toMatchObject({ kind: "reserved" });
    await s.complete(r, { status: 200, body: {} });
  }
  expect(await s.reserve(req(100, "a", 8000000))).toMatchObject({
    kind: "limited",
  });
  expect(await s.reserve(req(101, "a", 86400000))).toMatchObject({
    kind: "reserved",
  });
});
it("limits global day to 500", async () => {
  const s = stub();
  for (let i = 0; i < 500; i++) {
    const r = req(i, `s${i}`);
    expect(await s.reserve(r)).toMatchObject({ kind: "reserved" });
    await s.complete(r, { status: 200, body: {} });
  }
  expect(await s.reserve(req(501, "other"))).toMatchObject({ kind: "limited" });
}, 15000);

it("daily safety limit crosses KST midnight, retryAfter ends there", async () => {
  const s = stub();
  const midnight = Date.parse("2026-10-28T15:00:00Z");
  for (let i = 0; i < 100; i++) {
    const r = req(i, "kst", midnight - 7200000 + i * 60000);
    await s.reserve(r);
    await s.complete(r, { status: 200, body: {} });
  }
  expect(await s.reserve(req(101, "kst", midnight - 10000))).toMatchObject({
    kind: "limited",
    retryAfter: 10,
  });
  expect(await s.reserve(req(102, "kst", midnight))).toMatchObject({
    kind: "reserved",
  });
});
