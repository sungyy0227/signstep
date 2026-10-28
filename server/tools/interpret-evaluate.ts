// Phase 20C: paid evaluation of the sign interpreter with the production instructions and validation.
// Usage (server/): npx.cmd tsx tools/interpret-evaluate.ts <manifest> --cap N [--repeats id1,id2] [--confirm-paid]
// Without --confirm-paid it only prints the plan. Results append to results.jsonl next to the manifest;
// cases already recorded are skipped, so a rerun bills only what is missing.
import { readFile, appendFile, writeFile } from "node:fs/promises";
import { createHash } from "node:crypto";
import { dirname, resolve } from "node:path";
import { interpret, INTERPRET_MODEL, TAXONOMY_VERSION, instructions } from "../src/interpret";
import { validateJpeg } from "../src/contract";
import { aggregateInterpret, validateInterpretManifest, type InterpretRecord } from "./interpret-evaluation";

const args = process.argv.slice(2);
const manifestPath = resolve(args[0]);
const flag = (name: string) => {
  const i = args.indexOf(name);
  return i < 0 ? undefined : args[i + 1];
};
const cap = Number(flag("--cap") ?? 0);
const repeats = (flag("--repeats") ?? "").split(",").filter(Boolean);
const paid = args.includes("--confirm-paid");
const price = { priceInputPerMillion: 1, priceOutputPerMillion: 5 }; // Terra, checked 2026-10-28 (pilot protocol)

const dir = dirname(manifestPath);
const manifest = validateInterpretManifest(JSON.parse(await readFile(manifestPath, "utf8")));
const photos = new Map<string, Uint8Array>();
for (const c of manifest.cases) {
  const bytes = new Uint8Array(await readFile(resolve(dir, c.image)));
  if (createHash("sha256").update(bytes).digest("hex") !== c.sha256) throw new Error(`${c.id}: sha256`);
  if (bytes.length > 2 * 1024 * 1024) throw new Error(`${c.id}: too large`);
  validateJpeg(bytes);
  photos.set(c.id, bytes);
}
const resultsPath = resolve(dir, "results.jsonl");
const promptHash = createHash("sha256").update(instructions()).digest("hex").slice(0, 16);
let done: (InterpretRecord & { promptHash: string })[] = [];
try {
  done = (await readFile(resultsPath, "utf8")).split("\n").filter(Boolean).map((l) => JSON.parse(l));
} catch {}
if (done.some((r) => r.promptHash !== promptHash))
  throw new Error("results.jsonl was made with other instructions; use a new folder");
const key = (id: string, repeat: number) => `${id}#${repeat}`;
const have = new Set(done.map((r) => key(r.id, r.repeat)));
const jobs = [
  ...manifest.cases.map((c) => ({ id: c.id, repeat: 0 })),
  ...repeats.map((id) => ({ id, repeat: 1 })),
].filter((j) => !have.has(key(j.id, j.repeat)));
console.log(JSON.stringify({ model: INTERPRET_MODEL, taxonomy: TAXONOMY_VERSION, promptHash, cases: manifest.cases.length, pending: jobs.length, cap, paid }));
if (jobs.length > cap) throw new Error(`pending ${jobs.length} exceeds cap ${cap}`);
if (paid) {
  const env = await readFile(resolve(dir, "../../../.env"), "utf8").catch(() => readFile(resolve("../.env"), "utf8"));
  const apiKey = env.split(/\r?\n/).find((l) => l.trim().startsWith("OPENAI_API_KEY="))?.split("=").slice(1).join("=").trim().replace(/^["']|["']$/g, "");
  if (!apiKey) throw new Error("OPENAI_API_KEY missing in root .env");
  for (const job of jobs) {
    const start = performance.now();
    let record: InterpretRecord & { promptHash: string; time: string };
    try {
      const r = await interpret(photos.get(job.id)!, apiKey, fetch, 60000);
      record = {
        ...job, ok: true, status: r.interpretation.status, categoryId: r.interpretation.categoryId,
        descriptionId: r.interpretation.descriptionId, inputTokens: r.inputTokens, outputTokens: r.outputTokens,
        latencyMs: Math.round(performance.now() - start), promptHash, time: new Date().toISOString(),
      };
    } catch (e: any) {
      record = { ...job, ok: false, error: e?.code ?? "ERROR", latencyMs: Math.round(performance.now() - start), promptHash, time: new Date().toISOString() };
    }
    await appendFile(resultsPath, JSON.stringify(record) + "\n");
    done.push(record);
    console.log(JSON.stringify({ id: job.id, repeat: job.repeat, ok: record.ok, status: record.status, categoryId: record.categoryId, descriptionId: record.descriptionId, ms: record.latencyMs, error: record.error }));
    if (record.error === "BUDGET_EXHAUSTED") break;
  }
}
const summary = aggregateInterpret(manifest.cases, done, price);
const repeatDisagreements = done
  .filter((r) => r.repeat === 1)
  .filter((r) => {
    const first = done.find((f) => f.id === r.id && f.repeat === 0);
    return first && [first.status, first.categoryId, first.descriptionId].join() !== [r.status, r.categoryId, r.descriptionId].join();
  })
  .map((r) => r.id);
await writeFile(resolve(dir, "summary.json"), JSON.stringify({ model: INTERPRET_MODEL, taxonomy: TAXONOMY_VERSION, promptHash, price, labelReview: manifest.labelReview, repeatDisagreements, ...summary }, null, 1));
console.log(JSON.stringify({ ...summary, mistakes: summary.mistakes.length, repeatDisagreements }));
