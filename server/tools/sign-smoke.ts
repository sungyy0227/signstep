// Phase 23D: paid smoke check of the sign meaning interpreter with the production instructions and validation.
// Usage (server/): npx.cmd tsx tools/sign-smoke.ts <manifest> --out <dir> --ids a:en,b:ja --cap N [--confirm-paid]
// The manifest is a Phase 20 set (cases with image and sha256). Without --confirm-paid it only prints the plan.
// Results append to <dir>/results.jsonl; cases already recorded are skipped, so a rerun bills only what is missing.
import { readFile, appendFile, writeFile, mkdir } from "node:fs/promises";
import { createHash } from "node:crypto";
import { dirname, resolve } from "node:path";
import { interpret, instructions, INTERPRET_MODEL, INTERPRET_VERSION, LANGUAGES, type Language } from "../src/interpret";
import { validateJpeg } from "../src/contract";

const args = process.argv.slice(2);
const flag = (name: string) => {
  const i = args.indexOf(name);
  return i < 0 ? undefined : args[i + 1];
};
const manifestPath = resolve(args[0]);
const out = resolve(flag("--out") ?? "");
const cap = Number(flag("--cap") ?? 0);
const paid = args.includes("--confirm-paid");
const price = { inputPerMillion: 1, outputPerMillion: 5 }; // Terra, as checked 2026-10-28 for Phase 20
const jobs = (flag("--ids") ?? "").split(",").filter(Boolean).map((pair) => {
  const [id, language = "en"] = pair.split(":");
  if (!LANGUAGES.includes(language as Language)) throw new Error(`${id}: language ${language}`);
  return { id, language: language as Language };
});

const manifest = JSON.parse(await readFile(manifestPath, "utf8"));
const cases = new Map<string, { image: string; sha256: string; tags?: string[] }>(
  manifest.cases.map((c: any) => [c.id, c]),
);
const photos = new Map<string, Uint8Array>();
for (const job of jobs) {
  const c = cases.get(job.id);
  if (!c) throw new Error(`${job.id}: not in manifest`);
  const bytes = new Uint8Array(await readFile(resolve(dirname(manifestPath), c.image)));
  if (createHash("sha256").update(bytes).digest("hex") !== c.sha256) throw new Error(`${job.id}: sha256`);
  validateJpeg(bytes);
  photos.set(job.id, bytes);
}
await mkdir(out, { recursive: true });
const resultsPath = resolve(out, "results.jsonl");
const promptHash = createHash("sha256").update(LANGUAGES.map(instructions).join("\n")).digest("hex").slice(0, 16);
let done: any[] = [];
try {
  done = (await readFile(resultsPath, "utf8")).split("\n").filter(Boolean).map((l) => JSON.parse(l));
} catch {}
if (done.some((r) => r.promptHash !== promptHash)) throw new Error("results.jsonl was made with other instructions; use a new folder");
const pending = jobs.filter((j) => !done.some((r) => r.id === j.id && r.language === j.language));
console.log(JSON.stringify({ model: INTERPRET_MODEL, version: INTERPRET_VERSION, promptHash, pending: pending.length, cap, paid }));
if (pending.length > cap) throw new Error(`pending ${pending.length} exceeds cap ${cap}`);
if (paid) {
  const env = await readFile(resolve("../.env"), "utf8");
  const apiKey = env.split(/\r?\n/).find((l) => l.trim().startsWith("OPENAI_API_KEY="))?.split("=").slice(1).join("=").trim().replace(/^["']|["']$/g, "");
  if (!apiKey) throw new Error("OPENAI_API_KEY missing in root .env");
  for (const job of pending) {
    const start = performance.now();
    let record: any;
    try {
      const r = await interpret(photos.get(job.id)!, job.language, apiKey, fetch, 60000);
      record = { ...job, ok: true, ...r.interpretation, inputTokens: r.inputTokens, outputTokens: r.outputTokens };
    } catch (e: any) {
      record = { ...job, ok: false, error: e?.code ?? "ERROR" };
    }
    record = { ...record, tags: cases.get(job.id)!.tags ?? [], latencyMs: Math.round(performance.now() - start), promptHash, time: new Date().toISOString() };
    await appendFile(resultsPath, JSON.stringify(record) + "\n");
    done.push(record);
    console.log(JSON.stringify({ id: job.id, language: job.language, ok: record.ok, status: record.status, koreanText: record.koreanText, ms: record.latencyMs, error: record.error }));
    if (record.error === "BUDGET_EXHAUSTED") break;
  }
}
const ok = done.filter((r) => r.ok);
const ms = done.map((r) => r.latencyMs).sort((a, b) => a - b);
const cost = ok.reduce((s, r) => s + (r.inputTokens * price.inputPerMillion + r.outputTokens * price.outputPerMillion) / 1e6, 0);
const summary = {
  model: INTERPRET_MODEL,
  version: INTERPRET_VERSION,
  promptHash,
  calls: done.length,
  statuses: Object.fromEntries(["READ", "UNREADABLE", "NO_KOREAN"].map((s) => [s, ok.filter((r) => r.status === s).length])),
  errors: done.filter((r) => !r.ok).map((r) => ({ id: r.id, error: r.error })),
  medianMs: ms[Math.floor(ms.length / 2)] ?? null,
  maxMs: ms.at(-1) ?? null,
  estimatedUsd: Number(cost.toFixed(4)),
  perCallUsd: ok.length ? Number((cost / ok.length).toFixed(4)) : null,
  price,
};
await writeFile(resolve(out, "summary.json"), JSON.stringify(summary, null, 1));
console.log(JSON.stringify(summary));
