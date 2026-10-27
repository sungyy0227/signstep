import { appendFile, readFile, writeFile } from "node:fs/promises";
import { createHash } from "node:crypto";
import { dirname, resolve } from "node:path";
import { parseArgs } from "node:util";
import { judge } from "../src/judge";
import { MISSIONS } from "../src/missions";
import { CONFIDENCE_THRESHOLD } from "../src/policy";
import { validateJpeg } from "../src/contract";
import { ApiError } from "../src/errors";
import {
  aggregate,
  assertHoldoutReady,
  labelReviewStatus,
  planCalls,
  validateManifest,
  type CallRecord,
} from "./evaluation";
// Calls JEV directly with the production prompt/policy to measure tokens and latency.
// Never prints the key, photo bytes or raw provider responses. Every new call may be billed.
const { values, positionals } = parseArgs({
  allowPositionals: true,
  options: {
    split: { type: "string", default: "dev" },
    reps: { type: "string", default: "1" },
    cap: { type: "string" },
    threshold: { type: "string" },
    "price-input": { type: "string", default: "0.042" },
    "price-output": { type: "string", default: "0" },
    "confirm-paid": { type: "boolean", default: false },
  },
});
const [manifestPath] = positionals;
if (!manifestPath || !values.cap)
  throw new Error(
    "사용법: tsx tools/evaluate.ts <manifest.json> --split dev|holdout --cap N [--reps 1] [--threshold 0.9] [--confirm-paid]",
  );
const split = values.split;
if (split !== "dev" && split !== "holdout")
  throw new Error("--split은 dev 또는 holdout입니다.");
const threshold = Number(values.threshold ?? CONFIDENCE_THRESHOLD);
// The holdout is scored only with the frozen production threshold; tuning stays on dev.
if (split === "holdout" && threshold !== CONFIDENCE_THRESHOLD)
  throw new Error(
    `holdout은 고정 임계값 ${CONFIDENCE_THRESHOLD}로만 평가합니다.`,
  );
const root = dirname(resolve(manifestPath));
const manifest = validateManifest(
  JSON.parse(await readFile(manifestPath, "utf8")),
  Object.keys(MISSIONS),
);
if (split === "holdout") assertHoldoutReady(manifest);
const cases = manifest.cases.filter((c) => c.split === split);
// Hash of the files that define prompt, missions and policy: results from other versions never mix.
const codeHash = createHash("sha256")
  .update(
    (
      await Promise.all(
        ["../src/judge.ts", "../src/missions.ts", "../src/policy.ts"].map((f) =>
          readFile(new URL(f, import.meta.url), "utf8"),
        ),
      )
    )
      .join("\0")
      .replace(/\r\n/g, "\n"),
  )
  .digest("hex");
const photos = new Map<string, Uint8Array>();
for (const c of cases) {
  const bytes = new Uint8Array(await readFile(resolve(root, c.image)));
  if (createHash("sha256").update(bytes).digest("hex") !== c.sha256)
    throw new Error(`${c.id}: sha256 불일치`);
  if (bytes.length > 2 * 1024 * 1024) throw new Error(`${c.id}: 2MiB 초과`);
  try {
    validateJpeg(bytes);
  } catch (e) {
    throw new Error(`${c.id}: 서버 규격 위반 ${(e as Error).message}`);
  }
  photos.set(c.id, bytes);
}
const resultsPath = resolve(root, `results-${split}.jsonl`);
const records: CallRecord[] = (
  await readFile(resultsPath, "utf8").catch(() => "")
)
  .split(/\r?\n/)
  .filter(Boolean)
  .map((l) => JSON.parse(l));
if (records.some((r) => r.codeHash !== codeHash))
  throw new Error(
    `${resultsPath}에 다른 프롬프트/정책 결과가 있습니다. 새 폴더에서 평가하세요.`,
  );
const plan = planCalls(
  cases,
  Number(values.reps),
  new Set(records.map((r) => `${r.caseId}#${r.rep}`)),
  Number(values.cap),
);
console.log(
  JSON.stringify({
    split,
    cases: cases.length,
    plannedPaidCalls: plan.length,
    codeHash,
  }),
);
if (plan.length && !values["confirm-paid"]) {
  console.log(
    "과금 가능 호출이 있습니다. 확인 후 --confirm-paid로 다시 실행하세요.",
  );
  process.exit(0);
}
let key = "";
if (plan.length) {
  const env = await readFile(new URL("../../.env", import.meta.url), "utf8");
  key =
    env
      .split(/\r?\n/)
      .find((l) => l.startsWith("JEV_API_KEY="))
      ?.slice("JEV_API_KEY=".length)
      .replace(/^['"]|['"]$/g, "") ?? "";
  if (!key) throw new Error("루트 .env의 JEV_API_KEY가 필요합니다.");
}
for (const p of plan) {
  const c = cases.find((x) => x.id === p.caseId)!;
  const start = performance.now();
  let record: CallRecord;
  try {
    const a = await judge(photos.get(c.id)!, c.missionId, key);
    record = {
      ...p,
      ok: true,
      choice: a.choice,
      confidence: a.confidence,
      inputTokens: a.inputTokens ?? 0,
      outputTokens: a.outputTokens ?? 0,
      latencyMs: Math.round(performance.now() - start),
      codeHash,
    };
  } catch (e) {
    record = {
      ...p,
      ok: false,
      errorCode: e instanceof ApiError ? e.code : "RUNNER_ERROR",
      latencyMs: Math.round(performance.now() - start),
      codeHash,
    };
  }
  await appendFile(resultsPath, JSON.stringify(record) + "\n");
  records.push(record);
  console.log(JSON.stringify({ caseId: p.caseId, rep: p.rep, ok: record.ok }));
  if (!record.ok && record.errorCode === "BUDGET_EXHAUSTED") break;
  await new Promise((r) => setTimeout(r, 1000));
}
const prices = {
  priceInputPerMillion: Number(values["price-input"]),
  priceOutputPerMillion: Number(values["price-output"]),
};
// aggregate() scores the holdout split; dev cases are scored by relabelling them for the sweep.
const asScored = cases.map((c) => ({ ...c, split: "holdout" as const }));
const summary =
  split === "holdout"
    ? aggregate(manifest.cases, records, { threshold, ...prices })
    : {
        sweep: [0.8, 0.85, 0.9, 0.95].map((t) =>
          aggregate(asScored, records, { threshold: t, ...prices }),
        ),
      };
await writeFile(
  resolve(root, `summary-${split}.json`),
  JSON.stringify(
    {
      codeHash,
      generatedAt: new Date().toISOString(),
      labelReview: labelReviewStatus(manifest),
      summary,
    },
    null,
    2,
  ),
);
console.log(JSON.stringify(summary, null, 2));
