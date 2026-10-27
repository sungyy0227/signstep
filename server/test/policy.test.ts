import { it, expect } from "vitest";
import { evaluatePolicy } from "../src/policy";
it.each([
  // 0.70 fixed from the 17D dev split (artifacts/phase-17d/dev-sweep-fine.log).
  [0.699, "INSUFFICIENT", "LOW_CONFIDENCE"],
  [0.7, "MATCH", "MATCHED"],
  [1, "MATCH", "MATCHED"],
])("threshold %s", (confidence, verdict, reasonCode) => {
  expect(evaluatePolicy({ choice: "MATCH", confidence })).toEqual({
    verdict,
    reasonCode,
  });
});
it("keeps insufficient even with high confidence", () =>
  expect(evaluatePolicy({ choice: "INSUFFICIENT", confidence: 1 })).toEqual({
    verdict: "INSUFFICIENT",
    reasonCode: "NOT_ENOUGH_EVIDENCE",
  }));
it("negative result", () =>
  expect(evaluatePolicy({ choice: "NO_MATCH", confidence: 0.7 })).toEqual({
    verdict: "NO_MATCH",
    reasonCode: "NOT_MATCHED",
  }));
it.each([NaN, -1, 1.1, undefined])(
  "rejects invalid confidence %s",
  (confidence) =>
    expect(() => evaluatePolicy({ choice: "MATCH", confidence })).toThrow(
      "INVALID_UPSTREAM_RESPONSE",
    ),
);
