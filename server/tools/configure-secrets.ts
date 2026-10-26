import { readFile, writeFile } from "node:fs/promises";
import { randomBytes } from "node:crypto";
import { spawnSync } from "node:child_process";
const root = await readFile("../.env", "utf8");
const apiKey = root
  .split(/\r?\n/)
  .find((line) => /^\s*JEV_API_KEY=/.test(line))
  ?.split("=")
  .slice(1)
  .join("=")
  .trim()
  .replace(/^['"]|['"]$/g, "");
if (!apiKey) throw new Error("루트 .env에 JEV_API_KEY가 없습니다.");
let local = "";
try {
  local = await readFile(".dev.vars", "utf8");
} catch (e: any) {
  if (e.code !== "ENOENT") throw e;
}
const signingKey =
  local
    .split(/\r?\n/)
    .find((line) => line.startsWith("DEMO_SIGNING_KEY="))
    ?.slice(17)
    .trim() || randomBytes(32).toString("base64url");
if (signingKey.length < 32) throw new Error("서명 키 길이가 부족합니다.");
await writeFile(
  ".dev.vars",
  `JEV_API_KEY=${apiKey}\nDEMO_SIGNING_KEY=${signingKey}\n`,
  { mode: 0o600 },
);
const bundle = await readFile("dist/index.js", "utf8");
if (bundle.includes(apiKey) || bundle.includes(signingKey))
  throw new Error("배포 번들에 Secret이 포함되어 있습니다.");
// Secrets travel over stdin; neither command arguments nor output contains their values.
const r = spawnSync(
  process.execPath,
  ["node_modules/wrangler/bin/wrangler.js", "secret", "bulk"],
  {
    input: JSON.stringify({
      JEV_API_KEY: apiKey,
      DEMO_SIGNING_KEY: signingKey,
    }),
    encoding: "utf8",
  },
);
process.stdout.write(
  (r.stdout ?? "")
    .split(apiKey)
    .join("[REDACTED]")
    .split(signingKey)
    .join("[REDACTED]"),
);
process.stderr.write(
  (r.stderr ?? "")
    .split(apiKey)
    .join("[REDACTED]")
    .split(signingKey)
    .join("[REDACTED]"),
);
process.exitCode = r.status ?? 1;
