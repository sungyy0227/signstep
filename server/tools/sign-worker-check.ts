// Phase 23D: checks the deployed sign interpreter through the Worker with a demo token (paid: one call per photo).
// Usage (server/): npx.cmd tsx tools/sign-worker-check.ts <token file> <manifest> <out.jsonl> id:language ...
// Prints no token. Each photo is sent once, then again with the same ID (cache) and in another language (conflict).
import { readFile, appendFile } from "node:fs/promises";
import { dirname, resolve } from "node:path";

const [tokenFile, manifestPath, out, ...jobs] = process.argv.slice(2);
const base = "https://korean-sign-study.vanilla-flappy-bird.workers.dev";
const token = (await readFile(tokenFile, "utf8")).trim();
const installation = crypto.randomUUID();
const headers = { Authorization: `Bearer ${token}`, "X-Installation-Id": installation };
const manifest = JSON.parse(await readFile(manifestPath, "utf8"));
const log = async (record: object) => {
  await appendFile(out, JSON.stringify({ ...record, time: new Date().toISOString() }) + "\n");
  console.log(JSON.stringify(record));
};
const balance = async () => (await (await fetch(`${base}/v1/credits`, { headers })).json()) as any;

const health = await fetch(`${base}/health`);
await log({ check: "health", status: health.status, body: await health.json() });
const anonymous = await fetch(`${base}/v1/signs/interpret`, { method: "POST" });
await log({ check: "no token", status: anonymous.status });
async function send(fields: Record<string, string>, photo: Uint8Array) {
  const form = new FormData();
  for (const [k, v] of Object.entries(fields)) form.set(k, v);
  form.set("photo", new Blob([photo], { type: "image/jpeg" }), "photo.jpg");
  const start = Date.now();
  const r = await fetch(`${base}/v1/signs/interpret`, { method: "POST", headers, body: form });
  return { status: r.status, source: r.headers.get("X-Result-Source"), ms: Date.now() - start, body: (await r.json()) as any };
}
const first = manifest.cases[0];
const sample = new Uint8Array(await readFile(resolve(dirname(manifestPath), first.image)));
const old = await send({ taxonomyVersion: "shop-taxonomy-v1", requestId: crypto.randomUUID() }, sample);
await log({ check: "old shop request", status: old.status, error: old.body?.error?.code });
await log({ check: "balance before", ...(await balance()) });
for (const job of jobs) {
  const [id, language] = job.split(":");
  const c = manifest.cases.find((x: any) => x.id === id);
  const photo = new Uint8Array(await readFile(resolve(dirname(manifestPath), c.image)));
  const requestId = crypto.randomUUID();
  const fields = { interpretVersion: "sign-meaning-v1", language, requestId };
  const a = await send(fields, photo);
  await log({ check: "interpret", id, language, status: a.status, source: a.source, ms: a.ms, body: a.body });
  const again = await send(fields, photo);
  await log({ check: "same request", id, status: again.status, source: again.source, same: JSON.stringify(again.body) === JSON.stringify(a.body) });
  const other = await send({ ...fields, language: language === "en" ? "ja" : "en" }, photo);
  await log({ check: "other language", id, status: other.status, error: other.body?.error?.code });
  await log({ check: "balance after", id, ...(await balance()) });
}
