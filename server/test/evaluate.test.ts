import { describe, it, expect } from "vitest";
import {
  aggregate,
  assertHoldoutReady,
  labelReviewStatus,
  planCalls,
  verdict,
  validateManifest,
  type CallRecord,
  type EvalCase,
} from "../tools/evaluation";
import { MISSIONS } from "../src/missions";
import type { Choice } from "../src/policy";

const missionIds = Object.keys(MISSIONS);
const sha = (n: number) => n.toString(16).padStart(64, "0");
let seq = 0;
function c(over: Partial<EvalCase> = {}): EvalCase {
  seq += 1;
  return {
    id: `case-${seq}`,
    split: "holdout",
    storeId: `store-${seq}`,
    missionId: "cafe",
    expected: "MATCH",
    capture: "guided",
    contextual: false,
    source: "user-photo",
    image: `holdout/${seq}.jpg`,
    sha256: sha(seq),
    ...over,
  };
}
const ok = (
  e: EvalCase,
  choice: Choice,
  confidence = 0.95,
  rep = 0,
): CallRecord => ({
  caseId: e.id,
  rep,
  ok: true,
  choice,
  confidence,
  inputTokens: 1000,
  outputTokens: 10,
  latencyMs: 300,
});
const fail = (e: EvalCase, rep = 0): CallRecord => ({
  caseId: e.id,
  rep,
  ok: false,
  errorCode: "UPSTREAM_TIMEOUT",
  latencyMs: 15000,
});
const review = {
  method: "human",
  reviewer: "operator",
  reviewedAt: "2026-10-28",
};
// Label review done by a vision model because the user asked for it; never reported as human approval.
const aiReview = {
  method: "ai-vision-by-user-request",
  reviewer: "Codex vision review",
  reviewedAt: "2026-10-28",
  requestedBy: "project owner",
};
const opts = {
  threshold: 0.9,
  priceInputPerMillion: 0.042,
  priceOutputPerMillion: 0,
};

// A holdout that meets every structural requirement of design §6.
function readyHoldout(): EvalCase[] {
  const cases: EvalCase[] = [];
  for (let i = 0; i < 10; i++)
    cases.push(c({ expected: "MATCH", contextual: i < 5 }));
  for (let i = 0; i < 10; i++)
    cases.push(
      c({
        expected: "NO_MATCH",
        missionId: "bbq",
        boundary: i === 0 ? "butcher-vs-bbq" : undefined,
      }),
    );
  for (let i = 0; i < 10; i++)
    cases.push(c({ expected: "INSUFFICIENT", capture: "partial" }));
  return cases;
}

describe("manifest validation", () => {
  it("accepts a well-formed manifest", () => {
    const m = validateManifest(
      { schema: "field-eval-v1", labelReview: review, cases: [c()] },
      missionIds,
    );
    expect(m.cases).toHaveLength(1);
  });
  it.each([
    ["unknown mission", { missionId: "bank" }],
    ["unknown label", { expected: "MAYBE" }],
    ["unknown split", { split: "test" }],
    ["bad hash", { sha256: "xyz" }],
    ["absolute image path", { image: "C:/photos/a.jpg" }],
    ["parent image path", { image: "../a.jpg" }],
  ])("rejects %s", (_name, over) =>
    expect(() =>
      validateManifest(
        {
          schema: "field-eval-v1",
          labelReview: review,
          cases: [c(over as any)],
        },
        missionIds,
      ),
    ).toThrow(/case-/),
  );
  it("rejects the same store in dev and holdout", () => {
    const a = c({ split: "dev", storeId: "shared" });
    const b = c({ split: "holdout", storeId: "shared" });
    expect(() =>
      validateManifest(
        { schema: "field-eval-v1", labelReview: review, cases: [a, b] },
        missionIds,
      ),
    ).toThrow(/shared/);
  });
  it("rejects the same photo bytes in both splits and duplicate ids", () => {
    const a = c({ split: "dev", sha256: sha(999) });
    const b = c({ split: "holdout", sha256: sha(999) });
    expect(() =>
      validateManifest(
        { schema: "field-eval-v1", labelReview: review, cases: [a, b] },
        missionIds,
      ),
    ).toThrow(/sha256/);
    const d = c();
    expect(() =>
      validateManifest(
        {
          schema: "field-eval-v1",
          labelReview: review,
          cases: [d, { ...d, sha256: sha(998), storeId: "x" }],
        },
        missionIds,
      ),
    ).toThrow(/duplicate id/);
  });
});

describe("label review method", () => {
  const m = (labelReview: unknown) => ({
    schema: "field-eval-v1",
    labelReview,
    cases: [c()],
  });
  it.each([
    ["missing method", { reviewer: "x", reviewedAt: "2026-10-28" }],
    ["unknown method", { ...review, method: "guess" }],
    ["AI review without requester", { ...aiReview, requestedBy: " " }],
  ])("rejects %s", (_n, r) =>
    expect(() => validateManifest(m(r), missionIds)).toThrow(/labelReview/),
  );
  it("accepts a user-requested AI vision review as a distinct method", () => {
    const manifest = validateManifest(m(aiReview), missionIds);
    expect(labelReviewStatus(manifest)).toEqual({
      method: "ai-vision-by-user-request",
      humanApproved: false,
      reviewer: "Codex vision review",
      reviewedAt: "2026-10-28",
    });
  });
  it("reports a human review as human-approved and a missing one as pending", () => {
    expect(labelReviewStatus(validateManifest(m(review), missionIds))).toEqual({
      method: "human",
      humanApproved: true,
      reviewer: "operator",
      reviewedAt: "2026-10-28",
    });
    expect(labelReviewStatus(validateManifest(m(null), missionIds))).toEqual({
      method: "pending",
      humanApproved: false,
    });
  });
});

describe("holdout readiness", () => {
  const manifest = (cases: EvalCase[], labelReview: any = review) => ({
    schema: "field-eval-v1" as const,
    labelReview,
    cases,
  });
  it("accepts 10/10/10 with contextual and boundary cases", () =>
    expect(() => assertHoldoutReady(manifest(readyHoldout()))).not.toThrow());
  it("accepts a user-requested AI vision review", () =>
    expect(() =>
      assertHoldoutReady(manifest(readyHoldout(), aiReview)),
    ).not.toThrow());
  it("refuses without a user label review", () =>
    expect(() => assertHoldoutReady(manifest(readyHoldout(), null))).toThrow(
      /label review/,
    ));
  it("refuses fewer than 10 guided MATCH photos", () => {
    const cases = readyHoldout();
    cases[0] = { ...cases[0], capture: "partial" };
    expect(() => assertHoldoutReady(manifest(cases))).toThrow(/guided MATCH/);
  });
  it("refuses fewer than 5 contextual cases", () => {
    const cases = readyHoldout().map((x) => ({ ...x, contextual: false }));
    expect(() => assertHoldoutReady(manifest(cases))).toThrow(/contextual/);
  });
  it("refuses without a butcher/bbq boundary case", () => {
    const cases = readyHoldout().map((x) => ({ ...x, boundary: undefined }));
    expect(() => assertHoldoutReady(manifest(cases))).toThrow(/boundary/);
  });
  it("ignores dev cases when counting the holdout", () => {
    const cases = readyHoldout().map((x, i) =>
      i < 3 ? { ...x, split: "dev" as const } : x,
    );
    expect(() => assertHoldoutReady(manifest(cases))).toThrow(/holdout/);
  });
});

describe("policy boundary reuse", () => {
  it("applies the production policy at the configured threshold", () => {
    expect(verdict({ choice: "MATCH", confidence: 0.899 }, 0.9)).toBe(
      "INSUFFICIENT",
    );
    expect(verdict({ choice: "MATCH", confidence: 0.9 }, 0.9)).toBe("MATCH");
    expect(verdict({ choice: "MATCH", confidence: 0.92 }, 0.95)).toBe(
      "INSUFFICIENT",
    );
    expect(verdict({ choice: "INSUFFICIENT", confidence: 1 }, 0.5)).toBe(
      "INSUFFICIENT",
    );
  });
});

describe("aggregation", () => {
  it("passes when every criterion of design §6 holds", () => {
    const cases = readyHoldout();
    const records = cases.map((e) =>
      ok(e, e.expected === "MATCH" ? "MATCH" : e.expected),
    );
    const s = aggregate(cases, records, opts);
    expect(s.pass).toBe(true);
    expect(s.matchApproved).toEqual({ approved: 10, total: 10 });
    expect(s.insufficientHeld).toEqual({ held: 10, total: 10 });
    expect(s.falseApprovals).toBe(0);
  });
  it("fails on a single false approval of a wrong place", () => {
    const cases = readyHoldout();
    const records = cases.map((e) =>
      ok(e, e.expected === "NO_MATCH" && e.boundary ? "MATCH" : e.expected),
    );
    const s = aggregate(cases, records, opts);
    expect(s.falseApprovals).toBe(1);
    expect(s.pass).toBe(false);
    expect(s.failures.join()).toMatch(/false approval/);
  });
  it("does not count errors as approvals or holds", () => {
    const cases = readyHoldout();
    const records = cases.map((e, i) =>
      // 3 MATCH and 3 INSUFFICIENT calls fail: neither counts as correct.
      i < 3 || (i >= 20 && i < 23) ? fail(e) : ok(e, e.expected),
    );
    const s = aggregate(cases, records, opts);
    expect(s.matchApproved).toEqual({ approved: 7, total: 10 });
    expect(s.insufficientHeld).toEqual({ held: 7, total: 10 });
    expect(s.errors).toBe(6);
    expect(s.pass).toBe(false);
  });
  it("counts low confidence as a hold, not an approval", () => {
    const cases = readyHoldout();
    const records = cases.map((e, i) =>
      i < 3 ? ok(e, "MATCH", 0.85) : ok(e, e.expected),
    );
    const s = aggregate(cases, records, opts);
    expect(s.matchApproved.approved).toBe(7);
    expect(s.holdRate).toBeCloseTo(13 / 30);
  });
  it("reports partial-capture MATCH photos separately from guided ones", () => {
    const cases = [
      ...readyHoldout(),
      c({ expected: "MATCH", capture: "partial" }),
    ];
    const records = cases.map((e) => ok(e, e.expected));
    const s = aggregate(cases, records, opts);
    expect(s.matchApproved.total).toBe(10);
    expect(s.partialMatchApproved).toEqual({ approved: 1, total: 1 });
  });
  it("fails when a case has no record and rejects duplicate records", () => {
    const cases = readyHoldout();
    const records = cases.slice(1).map((e) => ok(e, e.expected));
    const s = aggregate(cases, records, opts);
    expect(s.pass).toBe(false);
    expect(s.failures.join()).toMatch(/missing/);
    expect(() => aggregate(cases, [...records, records[0]], opts)).toThrow(
      /duplicate/,
    );
  });
  it("converts tokens to cost and reports latency percentiles", () => {
    const cases = readyHoldout();
    const records = cases.map((e, i) => ({
      ...ok(e, e.expected),
      latencyMs: (i + 1) * 10,
      inputTokens: 2000,
      outputTokens: 5,
    }));
    const s = aggregate(cases, records, {
      ...opts,
      priceOutputPerMillion: 1,
    });
    expect(s.inputTokens).toBe(60000);
    expect(s.outputTokens).toBe(150);
    expect(s.costUsd).toBeCloseTo((60000 * 0.042 + 150 * 1) / 1e6, 12);
    expect(s.latencyMs).toEqual({ median: 155, p95: 290 });
  });
  it("only scores holdout cases", () => {
    const cases = [
      ...readyHoldout(),
      c({ split: "dev", expected: "NO_MATCH" }),
    ];
    const records = cases.map((e) =>
      e.split === "dev" ? ok(e, "MATCH") : ok(e, e.expected),
    );
    const s = aggregate(cases, records, opts);
    expect(s.falseApprovals).toBe(0);
    expect(s.pass).toBe(true);
  });
});

describe("call planning", () => {
  const cases = [c(), c(), c()];
  it("skips calls already recorded so reruns are not paid twice", () => {
    const plan = planCalls(cases, 2, new Set([`${cases[0].id}#0`]), 10);
    expect(plan).toHaveLength(5);
    expect(plan[0]).toEqual({ caseId: cases[0].id, rep: 1 });
  });
  it("refuses a plan above the call cap", () =>
    expect(() => planCalls(cases, 2, new Set(), 5)).toThrow(/cap/));
  it.each([0, -1, 1.5, NaN])("rejects invalid cap %s", (cap) =>
    expect(() => planCalls(cases, 1, new Set(), cap)).toThrow(/cap/),
  );
});
