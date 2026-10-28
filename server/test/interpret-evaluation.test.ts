import { describe, it, expect } from "vitest";
import {
  aggregateInterpret,
  validateInterpretManifest,
  type InterpretCase,
  type InterpretRecord,
} from "../tools/interpret-evaluation";

const base = { image: "set/a.jpg", sha256: "a".repeat(64), source: "downloaded", tags: [] as string[] };
const cases: InterpretCase[] = [
  { ...base, id: "porridge", expectedStatus: "IDENTIFIED", expectedCategory: "RESTAURANT", expectedDescriptions: ["KOREAN_PORRIDGE"], tags: ["brand"] },
  { ...base, id: "gimbap", expectedStatus: "IDENTIFIED", expectedCategory: "RESTAURANT", expectedDescriptions: ["GIMBAP_SNACKS"] },
  { ...base, id: "bbq", expectedStatus: "IDENTIFIED", expectedCategory: "RESTAURANT", expectedDescriptions: ["KOREAN_BBQ"] },
  { ...base, id: "plain-restaurant", expectedStatus: "IDENTIFIED", expectedCategory: "RESTAURANT", expectedDescriptions: ["RESTAURANT_GENERAL"] },
  { ...base, id: "cafe", expectedStatus: "IDENTIFIED", expectedCategory: "CAFE", expectedDescriptions: ["CAFE_GENERAL"] },
  { ...base, id: "cosmetics", expectedStatus: "UNSUPPORTED", expectedCategory: null, expectedDescriptions: [] },
  { ...base, id: "street", expectedStatus: "INSUFFICIENT", expectedCategory: null, expectedDescriptions: [], tags: ["multi-shop"] },
];
const ok = (id: string, status: string, categoryId: string | null, descriptionId: string | null, latencyMs = 1000): InterpretRecord => ({
  id,
  repeat: 0,
  ok: true,
  status,
  categoryId,
  descriptionId,
  latencyMs,
  inputTokens: 2000,
  outputTokens: 20,
});

describe("validateInterpretManifest", () => {
  it("accepts consistent labels", () => {
    expect(validateInterpretManifest({ schema: "interpret-eval-v1", labelReview: { method: "ai-vision-by-user-request", reviewer: "Claude", reviewedAt: "2026-10-28", requestedBy: "user" }, cases }).cases).toHaveLength(7);
  });
  it.each([
    [{ ...cases[0], expectedDescriptions: ["KOREAN_BBQ", "CAFE_GENERAL"] }, "belong"],
    [{ ...cases[0], expectedCategory: "NIGHTCLUB" }, "category"],
    [{ ...cases[5], expectedCategory: "CAFE" }, "null"],
    [{ ...cases[0], expectedDescriptions: [] }, "description"],
  ])("rejects %j", (bad, message) => {
    expect(() => validateInterpretManifest({ schema: "interpret-eval-v1", labelReview: null, cases: [bad] })).toThrow(message);
  });
});

describe("aggregateInterpret", () => {
  const records = [
    ok("porridge", "IDENTIFIED", "RESTAURANT", "KOREAN_PORRIDGE", 1000),
    ok("gimbap", "IDENTIFIED", "RESTAURANT", "RESTAURANT_GENERAL", 1200), // fell back to general
    ok("bbq", "IDENTIFIED", "RESTAURANT", "SOUP_AND_STEW", 1400), // category right, description wrong
    ok("plain-restaurant", "IDENTIFIED", "RESTAURANT", "NOODLES", 1600), // invented a specific type
    ok("cafe", "IDENTIFIED", "BAKERY", "BAKERY_GENERAL", 1800), // wrong category
    ok("cosmetics", "UNSUPPORTED", null, null, 2000),
    { id: "street", repeat: 0, ok: false, error: "UPSTREAM_TIMEOUT", latencyMs: 20000 },
  ];
  const s = aggregateInterpret(cases, records, { priceInputPerMillion: 1, priceOutputPerMillion: 5 });
  it("separates category accuracy from description accuracy", () => {
    expect(s.identifiedAnswers).toBe(5);
    expect(s.categoryCorrectOfIdentified).toBe(4);
    expect(s.categoryCorrectOfExpectedIdentified).toEqual({ correct: 4, of: 5 });
    expect(s.specificExpected).toBe(3);
    expect(s.specificCorrect).toBe(1);
    expect(s.categoryRightDescriptionWrong).toBe(1);
    expect(s.fellBackToGeneral).toBe(1);
    expect(s.generalExpected).toBe(2); // plain-restaurant and cafe; the cafe answer has the wrong category
    expect(s.inventedSpecific).toBe(1);
  });
  it("counts abstentions, unsupported and errors apart, never as results", () => {
    expect(s.statusCounts).toEqual({ IDENTIFIED: 5, UNSUPPORTED: 1, INSUFFICIENT: 0 });
    expect(s.unsupportedCorrect).toEqual({ correct: 1, of: 1 });
    expect(s.insufficientCorrect).toEqual({ correct: 0, of: 1 });
    expect(s.errors).toBe(1);
    expect(s.missing).toEqual([]);
  });
  it("reports latency, cost and duplicate calls", () => {
    expect(s.latency.medianMs).toBe(1600);
    expect(s.latency.p95Ms).toBe(20000);
    expect(s.costUsd).toBeCloseTo((6 * 2000 * 1 + 6 * 20 * 5) / 1e6, 10);
    expect(s.costPerPhotoUsd).toBeCloseTo(s.costUsd / 7, 10);
    expect(s.duplicateCalls).toBe(0);
  });
  it("flags cases without a record and repeated calls", () => {
    const extra = aggregateInterpret(cases, [...records.slice(0, 6), records[0]], { priceInputPerMillion: 1, priceOutputPerMillion: 5 });
    expect(extra.missing).toEqual(["street"]);
    expect(extra.duplicateCalls).toBe(1);
  });
  it("breaks results down by tag", () => {
    expect(s.byTag["brand"]).toEqual({ n: 1, statusMatch: 1, categoryCorrect: 1, descriptionCorrect: 1 });
    expect(s.byTag["multi-shop"]).toEqual({ n: 1, statusMatch: 0, categoryCorrect: 0, descriptionCorrect: 0 });
  });
});
