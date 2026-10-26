import { ApiError } from "./errors";
export type Choice = "MATCH" | "NO_MATCH" | "INSUFFICIENT";
export interface JevChoice {
  choice: Choice;
  confidence: number;
  inputTokens?: number;
  outputTokens?: number;
}
export function evaluatePolicy(answer: JevChoice) {
  if (
    !["MATCH", "NO_MATCH", "INSUFFICIENT"].includes(answer.choice) ||
    !Number.isFinite(answer.confidence) ||
    answer.confidence < 0 ||
    answer.confidence > 1
  )
    throw new ApiError(502, "INVALID_UPSTREAM_RESPONSE");
  if (answer.choice === "INSUFFICIENT")
    return { verdict: "INSUFFICIENT", reasonCode: "NOT_ENOUGH_EVIDENCE" };
  if (answer.confidence < 0.9)
    return { verdict: "INSUFFICIENT", reasonCode: "LOW_CONFIDENCE" };
  return {
    verdict: answer.choice,
    reasonCode: answer.choice === "MATCH" ? "MATCHED" : "NOT_MATCHED",
  };
}
