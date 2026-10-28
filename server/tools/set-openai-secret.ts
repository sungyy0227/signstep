// Registers OPENAI_API_KEY (from the root .env) as a Worker Secret over stdin. The key never appears in
// arguments, files or output. Other secrets (signing key, revocations, enable switch) are not touched.
import { readFile } from "node:fs/promises";
import { spawnSync } from "node:child_process";
const key = (await readFile("../.env", "utf8"))
  .split(/\r?\n/)
  .find((line) => /^\s*OPENAI_API_KEY=/.test(line))
  ?.split("=")
  .slice(1)
  .join("=")
  .trim()
  .replace(/^['"]|['"]$/g, "");
if (!key) throw new Error("루트 .env에 OPENAI_API_KEY가 없습니다.");
const bundle = await readFile("dist/index.js", "utf8");
if (bundle.includes(key)) throw new Error("배포 번들에 Secret이 포함되어 있습니다.");
const r = spawnSync(process.execPath, ["node_modules/wrangler/bin/wrangler.js", "secret", "put", "OPENAI_API_KEY"], {
  input: key,
  encoding: "utf8",
});
process.stdout.write((r.stdout ?? "").split(key).join("[REDACTED]"));
process.stderr.write((r.stderr ?? "").split(key).join("[REDACTED]"));
process.exitCode = r.status ?? 1;
