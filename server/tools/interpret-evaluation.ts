// Pure scoring for the sign interpreter evaluation (Phase 20C). No network, no files.
import taxonomy from "../src/taxonomy.json";

const CATEGORIES = new Set(taxonomy.categories.map((c) => c.id));
const DESCRIPTIONS = new Map(taxonomy.descriptions.map((d) => [d.id, d]));
const STATUSES = ["IDENTIFIED", "UNSUPPORTED", "INSUFFICIENT"] as const;
type Status = (typeof STATUSES)[number];

export interface InterpretCase {
  id: string;
  image: string;
  sha256: string;
  source: string;
  expectedStatus: Status;
  expectedCategory: string | null;
  /** Acceptable descriptions, best first. A GENERAL first entry means the photo shows no specific type. */
  expectedDescriptions: string[];
  tags: string[];
  note?: string;
  attribution?: unknown;
}
export interface InterpretManifest {
  schema: "interpret-eval-v1";
  labelReview: {
    method: "human" | "ai-vision-by-user-request" | "ai-vision-draft";
    reviewer: string;
    reviewedAt: string;
    requestedBy?: string;
    note?: string;
  } | null;
  cases: InterpretCase[];
}
export interface InterpretRecord {
  id: string;
  repeat: number;
  ok: boolean;
  status?: string;
  categoryId?: string | null;
  descriptionId?: string | null;
  error?: string;
  latencyMs: number;
  inputTokens?: number;
  outputTokens?: number;
}

export function validateInterpretManifest(input: any): InterpretManifest {
  if (input?.schema !== "interpret-eval-v1" || !Array.isArray(input.cases)) throw new Error("schema");
  const ids = new Set<string>();
  for (const c of input.cases as InterpretCase[]) {
    if (!c.id || ids.has(c.id)) throw new Error(`duplicate or missing id ${c.id}`);
    ids.add(c.id);
    if (!STATUSES.includes(c.expectedStatus)) throw new Error(`${c.id}: status`);
    if (c.expectedStatus !== "IDENTIFIED") {
      if (c.expectedCategory !== null || c.expectedDescriptions.length) throw new Error(`${c.id}: must be null`);
      continue;
    }
    if (!CATEGORIES.has(c.expectedCategory!)) throw new Error(`${c.id}: category`);
    if (!c.expectedDescriptions.length) throw new Error(`${c.id}: description required`);
    for (const d of c.expectedDescriptions)
      if (DESCRIPTIONS.get(d)?.category !== c.expectedCategory) throw new Error(`${c.id}: ${d} must belong to ${c.expectedCategory}`);
  }
  return input as InterpretManifest;
}

const isGeneral = (id: string | null | undefined) => !!id && DESCRIPTIONS.get(id)?.level === "GENERAL";

function percentile(values: number[], p: number): number {
  if (!values.length) return 0;
  const sorted = [...values].sort((a, b) => a - b);
  return sorted[Math.max(0, Math.ceil((p / 100) * sorted.length) - 1)];
}

export function aggregateInterpret(
  cases: InterpretCase[],
  records: InterpretRecord[],
  price: { priceInputPerMillion: number; priceOutputPerMillion: number },
) {
  const first = new Map<string, InterpretRecord>();
  for (const r of records) if (r.repeat === 0 && !first.has(r.id)) first.set(r.id, r);
  const calls = new Map<string, number>();
  for (const r of records) if (r.repeat === 0) calls.set(r.id, (calls.get(r.id) ?? 0) + 1);
  const s = {
    cases: cases.length,
    calls: records.length,
    errors: 0,
    missing: [] as string[],
    duplicateCalls: [...calls.values()].reduce((a, n) => a + Math.max(0, n - 1), 0),
    statusCounts: { IDENTIFIED: 0, UNSUPPORTED: 0, INSUFFICIENT: 0 } as Record<Status, number>,
    statusMatch: 0,
    identifiedAnswers: 0,
    categoryCorrectOfIdentified: 0,
    categoryCorrectOfExpectedIdentified: { correct: 0, of: 0 },
    specificExpected: 0,
    specificCorrect: 0,
    fellBackToGeneral: 0,
    categoryRightDescriptionWrong: 0,
    generalExpected: 0,
    generalKept: 0,
    inventedSpecific: 0,
    unsupportedCorrect: { correct: 0, of: 0 },
    insufficientCorrect: { correct: 0, of: 0 },
    latency: { medianMs: 0, p95Ms: 0 },
    inputTokens: 0,
    outputTokens: 0,
    costUsd: 0,
    costPerPhotoUsd: 0,
    byTag: {} as Record<string, { n: number; statusMatch: number; categoryCorrect: number; descriptionCorrect: number }>,
    mistakes: [] as { id: string; expected: string; actual: string }[],
  };
  for (const r of records) {
    s.inputTokens += r.inputTokens ?? 0;
    s.outputTokens += r.outputTokens ?? 0;
  }
  s.costUsd = (s.inputTokens * price.priceInputPerMillion + s.outputTokens * price.priceOutputPerMillion) / 1e6;
  s.costPerPhotoUsd = cases.length ? s.costUsd / cases.length : 0;
  s.latency = {
    medianMs: percentile([...first.values()].map((r) => r.latencyMs), 50),
    p95Ms: percentile([...first.values()].map((r) => r.latencyMs), 95),
  };
  for (const c of cases) {
    const r = first.get(c.id);
    const tags = c.tags.map((t) => (s.byTag[t] ??= { n: 0, statusMatch: 0, categoryCorrect: 0, descriptionCorrect: 0 }));
    tags.forEach((t) => t.n++);
    if (c.expectedStatus === "IDENTIFIED") s.categoryCorrectOfExpectedIdentified.of++;
    if (c.expectedStatus === "UNSUPPORTED") s.unsupportedCorrect.of++;
    if (c.expectedStatus === "INSUFFICIENT") s.insufficientCorrect.of++;
    const specific = c.expectedStatus === "IDENTIFIED" && !isGeneral(c.expectedDescriptions[0]);
    if (specific) s.specificExpected++;
    else if (c.expectedStatus === "IDENTIFIED") s.generalExpected++;
    if (!r) {
      s.missing.push(c.id);
      continue;
    }
    if (!r.ok) {
      s.errors++;
      continue;
    }
    const status = r.status as Status;
    s.statusCounts[status]++;
    const statusMatch = status === c.expectedStatus;
    if (statusMatch) s.statusMatch++;
    const categoryCorrect = statusMatch && (status !== "IDENTIFIED" || r.categoryId === c.expectedCategory);
    const descriptionCorrect =
      categoryCorrect && (status !== "IDENTIFIED" || c.expectedDescriptions.includes(r.descriptionId!));
    if (status === "IDENTIFIED") {
      s.identifiedAnswers++;
      if (r.categoryId === c.expectedCategory) s.categoryCorrectOfIdentified++;
    }
    if (c.expectedStatus === "IDENTIFIED" && status === "IDENTIFIED" && r.categoryId === c.expectedCategory) {
      s.categoryCorrectOfExpectedIdentified.correct++;
      if (specific) {
        if (c.expectedDescriptions.includes(r.descriptionId!)) s.specificCorrect++;
        else if (isGeneral(r.descriptionId)) s.fellBackToGeneral++;
        else s.categoryRightDescriptionWrong++;
      } else if (c.expectedDescriptions.includes(r.descriptionId!)) s.generalKept++;
      else s.inventedSpecific++;
    }
    if (c.expectedStatus === "UNSUPPORTED" && statusMatch) s.unsupportedCorrect.correct++;
    if (c.expectedStatus === "INSUFFICIENT" && statusMatch) s.insufficientCorrect.correct++;
    for (const t of tags) {
      if (statusMatch) t.statusMatch++;
      if (categoryCorrect && status === "IDENTIFIED") t.categoryCorrect++;
      if (descriptionCorrect && status === "IDENTIFIED") t.descriptionCorrect++;
    }
    if (!descriptionCorrect)
      s.mistakes.push({
        id: c.id,
        expected: [c.expectedStatus, c.expectedCategory, c.expectedDescriptions.join("|")].join("/"),
        actual: [status, r.categoryId, r.descriptionId].join("/"),
      });
  }
  return s;
}
