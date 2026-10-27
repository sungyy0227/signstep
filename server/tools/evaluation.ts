import { evaluatePolicy, type Choice, type JevChoice } from "../src/policy";
// Pure evaluation rules for design §6. No I/O here, so the Workers test pool can run it.
export type Expected = Choice;
export interface EvalCase {
  id: string;
  split: "dev" | "holdout";
  storeId: string;
  missionId: string;
  expected: Expected;
  capture: "guided" | "partial";
  contextual: boolean;
  boundary?: string;
  source: "user-photo" | "downloaded";
  image: string;
  sha256: string;
}
// "ai-vision-by-user-request": labels reviewed by a vision model at the user's request.
// It unblocks the holdout like a human review but is never reported as human approval.
export const REVIEW_METHODS = ["human", "ai-vision-by-user-request"] as const;
export interface LabelReview {
  method: (typeof REVIEW_METHODS)[number];
  reviewer: string;
  reviewedAt: string;
  requestedBy?: string;
}
export interface Manifest {
  schema: "field-eval-v1";
  labelReview: LabelReview | null;
  cases: EvalCase[];
}
export type CallRecord =
  | {
      caseId: string;
      rep: number;
      ok: true;
      choice: Choice;
      confidence: number;
      inputTokens: number;
      outputTokens: number;
      latencyMs: number;
      codeHash?: string;
    }
  | {
      caseId: string;
      rep: number;
      ok: false;
      errorCode: string;
      latencyMs: number;
      codeHash?: string;
    };
export interface AggregateOptions {
  threshold: number;
  priceInputPerMillion: number;
  priceOutputPerMillion: number;
}
const CHOICES: readonly string[] = ["MATCH", "NO_MATCH", "INSUFFICIENT"];
const key = (caseId: string, rep: number) => `${caseId}#${rep}`;

export function validateManifest(
  input: unknown,
  missionIds: readonly string[],
): Manifest {
  const m = input as Manifest;
  const problems: string[] = [];
  if (m?.schema !== "field-eval-v1" || !Array.isArray(m.cases))
    throw new Error("manifest: schema must be field-eval-v1 with cases[]");
  const r = m.labelReview;
  if (
    r !== null &&
    (!REVIEW_METHODS.includes(r?.method) ||
      typeof r?.reviewer !== "string" ||
      !r.reviewer.trim() ||
      !/^\d{4}-\d{2}-\d{2}$/.test(r?.reviewedAt ?? "") ||
      (r.method === "ai-vision-by-user-request" &&
        (typeof r.requestedBy !== "string" || !r.requestedBy.trim())))
  )
    problems.push(
      `labelReview needs method (${REVIEW_METHODS.join("|")}), reviewer, reviewedAt (YYYY-MM-DD) and requestedBy for AI review, or null`,
    );
  const ids = new Set<string>();
  const stores = new Map<string, Set<string>>();
  const hashes = new Map<string, string>();
  for (const c of m.cases) {
    const id = typeof c?.id === "string" && c.id ? c.id : "(no id)";
    const bad = (why: string) => problems.push(`${id}: ${why}`);
    if (ids.has(id)) problems.push(`duplicate id ${id}`);
    ids.add(id);
    if (c.split !== "dev" && c.split !== "holdout")
      bad("split must be dev or holdout");
    if (typeof c.storeId !== "string" || !c.storeId) bad("storeId required");
    if (!missionIds.includes(c.missionId))
      bad(`unknown mission ${c.missionId}`);
    if (!CHOICES.includes(c.expected)) bad(`unknown label ${c.expected}`);
    if (c.capture !== "guided" && c.capture !== "partial")
      bad("capture must be guided or partial");
    if (typeof c.contextual !== "boolean") bad("contextual must be boolean");
    if (c.source !== "user-photo" && c.source !== "downloaded")
      bad("source must be user-photo or downloaded");
    if (
      typeof c.image !== "string" ||
      !/\.jpe?g$/i.test(c.image) ||
      /^([a-z]:|[\\/])/i.test(c.image) ||
      c.image.split(/[\\/]/).includes("..")
    )
      bad("image must be a relative .jpg path inside the set folder");
    if (!/^[0-9a-f]{64}$/.test(c.sha256 ?? ""))
      bad("sha256 must be 64 lowercase hex");
    else if (hashes.has(c.sha256))
      problems.push(
        `sha256 ${c.sha256.slice(0, 12)}… appears in ${hashes.get(c.sha256)} and ${id}`,
      );
    else hashes.set(c.sha256, id);
    if (typeof c.storeId === "string")
      stores.set(c.storeId, (stores.get(c.storeId) ?? new Set()).add(c.split));
  }
  // Variants of one store must stay on one side, or the holdout is not independent.
  for (const [store, splits] of stores)
    if (splits.size > 1)
      problems.push(`store ${store} appears in dev and holdout`);
  if (problems.length)
    throw new Error(`manifest invalid:\n- ${problems.join("\n- ")}`);
  return m;
}

export function assertHoldoutReady(m: Manifest): void {
  const h = m.cases.filter((c) => c.split === "holdout");
  const n = (f: (c: EvalCase) => boolean) => h.filter(f).length;
  const problems: string[] = [];
  if (!m.labelReview)
    problems.push(
      "no user label review recorded; labels must be reviewed before any model result",
    );
  if (h.length < 30) problems.push(`holdout has ${h.length} cases (need ≥30)`);
  const guided = n((c) => c.expected === "MATCH" && c.capture === "guided");
  if (guided < 10)
    problems.push(`holdout has ${guided} guided MATCH photos (need ≥10)`);
  for (const e of ["NO_MATCH", "INSUFFICIENT"] as const) {
    const k = n((c) => c.expected === e);
    if (k < 10) problems.push(`holdout has ${k} ${e} photos (need ≥10)`);
  }
  const contextual = n((c) => c.contextual);
  if (contextual < 5)
    problems.push(
      `holdout has ${contextual} contextual cases without the target word (need ≥5)`,
    );
  if (!n((c) => !!c.boundary))
    problems.push("holdout needs a butcher/bbq boundary case");
  if (problems.length)
    throw new Error(`evaluation set not ready:\n- ${problems.join("\n- ")}`);
}

export function labelReviewStatus(m: Manifest) {
  const r = m.labelReview;
  if (!r) return { method: "pending" as const, humanApproved: false };
  return {
    method: r.method,
    humanApproved: r.method === "human",
    reviewer: r.reviewer,
    reviewedAt: r.reviewedAt,
  };
}

export function verdict(answer: JevChoice, threshold: number): Choice {
  return evaluatePolicy(answer, threshold).verdict as Choice;
}

function percentile(sorted: number[], p: number): number | null {
  if (!sorted.length) return null;
  return sorted[Math.max(0, Math.ceil(p * sorted.length) - 1)];
}
function median(sorted: number[]): number | null {
  if (!sorted.length) return null;
  const mid = sorted.length >> 1;
  return sorted.length % 2 ? sorted[mid] : (sorted[mid - 1] + sorted[mid]) / 2;
}
// "≥8 of 10" generalised to ≥80% with at least 10 scored calls.
const meets = (hit: number, total: number) =>
  total >= 10 && hit * 10 >= total * 8;

export function aggregate(
  cases: EvalCase[],
  records: CallRecord[],
  o: AggregateOptions,
) {
  const seen = new Set<string>();
  for (const r of records) {
    const k = key(r.caseId, r.rep);
    if (seen.has(k)) throw new Error(`duplicate record ${k}`);
    seen.add(k);
  }
  const holdout = new Map(
    cases.filter((c) => c.split === "holdout").map((c) => [c.id, c]),
  );
  const scored = records.filter((r) => holdout.has(r.caseId));
  const matrix: Record<Expected, Record<Choice | "ERROR", number>> = {
    MATCH: { MATCH: 0, NO_MATCH: 0, INSUFFICIENT: 0, ERROR: 0 },
    NO_MATCH: { MATCH: 0, NO_MATCH: 0, INSUFFICIENT: 0, ERROR: 0 },
    INSUFFICIENT: { MATCH: 0, NO_MATCH: 0, INSUFFICIENT: 0, ERROR: 0 },
  };
  const matchApproved = { approved: 0, total: 0 };
  const partialMatchApproved = { approved: 0, total: 0 };
  const insufficientHeld = { held: 0, total: 0 };
  let falseApprovals = 0,
    insufficientApprovals = 0,
    errors = 0,
    holds = 0,
    inputTokens = 0,
    outputTokens = 0;
  const latencies: number[] = [];
  for (const r of scored) {
    const c = holdout.get(r.caseId)!;
    // An error is neither an approval nor a hold: it never counts as a correct answer.
    const v: Choice | "ERROR" = r.ok
      ? verdict({ choice: r.choice, confidence: r.confidence }, o.threshold)
      : "ERROR";
    matrix[c.expected][v] += 1;
    if (r.ok) {
      inputTokens += r.inputTokens;
      outputTokens += r.outputTokens;
      latencies.push(r.latencyMs);
    } else errors += 1;
    if (v === "INSUFFICIENT") holds += 1;
    if (c.expected === "MATCH") {
      const bucket =
        c.capture === "guided" ? matchApproved : partialMatchApproved;
      bucket.total += 1;
      if (v === "MATCH") bucket.approved += 1;
    }
    if (c.expected === "NO_MATCH" && v === "MATCH") falseApprovals += 1;
    if (c.expected === "INSUFFICIENT") {
      insufficientHeld.total += 1;
      if (v === "INSUFFICIENT") insufficientHeld.held += 1;
      if (v === "MATCH") insufficientApprovals += 1;
    }
  }
  const missing = [...holdout.keys()].filter(
    (id) => !scored.some((r) => r.caseId === id),
  );
  const failures: string[] = [];
  if (missing.length)
    failures.push(`missing records for ${missing.join(", ")}`);
  if (falseApprovals)
    failures.push(`${falseApprovals} false approval(s) of a wrong place`);
  if (!meets(matchApproved.approved, matchApproved.total))
    failures.push(
      `guided MATCH approved ${matchApproved.approved}/${matchApproved.total} (need ≥80% of ≥10)`,
    );
  if (!meets(insufficientHeld.held, insufficientHeld.total))
    failures.push(
      `INSUFFICIENT held ${insufficientHeld.held}/${insufficientHeld.total} (need ≥80% of ≥10)`,
    );
  latencies.sort((a, b) => a - b);
  return {
    threshold: o.threshold,
    calls: scored.length,
    matrix,
    matchApproved,
    partialMatchApproved,
    insufficientHeld,
    falseApprovals,
    insufficientApprovals,
    errors,
    holdRate: scored.length ? holds / scored.length : 0,
    inputTokens,
    outputTokens,
    costUsd:
      (inputTokens * o.priceInputPerMillion +
        outputTokens * o.priceOutputPerMillion) /
      1e6,
    latencyMs: { median: median(latencies), p95: percentile(latencies, 0.95) },
    failures,
    pass: failures.length === 0,
  };
}

export function planCalls(
  cases: EvalCase[],
  repetitions: number,
  done: Set<string>,
  cap: number,
): { caseId: string; rep: number }[] {
  if (!Number.isInteger(cap) || cap < 1)
    throw new Error("call cap must be a positive integer");
  if (!Number.isInteger(repetitions) || repetitions < 1)
    throw new Error("repetitions must be a positive integer");
  const plan = cases
    .flatMap((c) =>
      Array.from({ length: repetitions }, (_, rep) => ({ caseId: c.id, rep })),
    )
    .filter((p) => !done.has(key(p.caseId, p.rep)));
  if (plan.length > cap)
    throw new Error(
      `plan of ${plan.length} paid calls exceeds the call cap ${cap}`,
    );
  return plan;
}
