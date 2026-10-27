import { ApiError } from "./errors";
export type Choice = "MATCH" | "NO_MATCH" | "INSUFFICIENT";
export interface JevChoice {
  choice: Choice;
  confidence: number;
  inputTokens?: number;
  outputTokens?: number;
}
// The production threshold is fixed here; the evaluation runner may sweep it on the dev split only.
// 0.70: lowest dev threshold keeping zero wrong approvals with a 0.1 margin over the highest wrong MATCH (0.56).
export const CONFIDENCE_THRESHOLD = 0.7;
export function evaluatePolicy(
  answer: JevChoice,
  threshold = CONFIDENCE_THRESHOLD,
) {
  if (
    !["MATCH", "NO_MATCH", "INSUFFICIENT"].includes(answer.choice) ||
    !Number.isFinite(answer.confidence) ||
    answer.confidence < 0 ||
    answer.confidence > 1
  )
    throw new ApiError(502, "INVALID_UPSTREAM_RESPONSE");
  if (answer.choice === "INSUFFICIENT")
    return { verdict: "INSUFFICIENT", reasonCode: "NOT_ENOUGH_EVIDENCE" };
  if (answer.confidence < threshold)
    return { verdict: "INSUFFICIENT", reasonCode: "LOW_CONFIDENCE" };
  return {
    verdict: answer.choice,
    reasonCode: answer.choice === "MATCH" ? "MATCHED" : "NOT_MATCHED",
  };
}
