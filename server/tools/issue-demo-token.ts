import { readFile, writeFile } from "node:fs/promises";
import { resolve } from "node:path";
import { MAX_TOKEN_SECONDS, signToken } from "../src/access";
// Never print the bearer token. The output extension is ignored by server/.gitignore.
const [sub, output = "demo-token.secret", hoursText = "24"] =
  process.argv.slice(2);
if (!sub || !/^[a-zA-Z0-9_-]{1,64}$/.test(sub))
  throw new Error("시험자별 sub가 필요합니다.");
const hours = Number(hoursText);
if (!Number.isFinite(hours) || hours <= 0 || hours * 3600 > MAX_TOKEN_SECONDS)
  throw new Error("유효시간은 0 초과 72시간 이하입니다.");
if (!output.endsWith(".secret"))
  throw new Error("출력 파일 확장자는 .secret이어야 합니다.");
const local = await readFile(resolve(".dev.vars"), "utf8");
const key = local
  .split(/\r?\n/)
  .find((line) => line.startsWith("DEMO_SIGNING_KEY="))
  ?.slice("DEMO_SIGNING_KEY=".length)
  .replace(/^['"]|['"]$/g, "");
if (!key) throw new Error(".dev.vars의 DEMO_SIGNING_KEY가 필요합니다.");
const now = Math.floor(Date.now() / 1000);
const claims = {
  sub,
  jti: crypto.randomUUID(),
  iat: now,
  exp: now + Math.floor(hours * 3600),
};
await writeFile(output, await signToken(claims, key), {
  mode: 0o600,
  flag: "wx",
});
console.log(
  JSON.stringify({
    file: resolve(output),
    jti: claims.jti,
    expiresAt: new Date(claims.exp * 1000).toISOString(),
  }),
);
