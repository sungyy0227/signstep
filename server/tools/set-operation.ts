import { spawnSync } from "node:child_process";
const [name, value] = process.argv.slice(2);
if (name !== "SERVICE_ENABLED" && name !== "REVOKED_JTIS")
  throw new Error("SERVICE_ENABLED 또는 REVOKED_JTIS만 변경할 수 있습니다.");
if (
  value === undefined ||
  (name === "SERVICE_ENABLED" && !["true", "false"].includes(value))
)
  throw new Error("운영 설정 값이 필요합니다.");
if (
  name === "REVOKED_JTIS" &&
  value !== "-" &&
  !/^[a-zA-Z0-9_,-]+$/.test(value)
)
  throw new Error("쉼표 구분 jti 또는 비어 있음 표시 -를 입력하세요.");
const result = spawnSync(
  process.execPath,
  ["node_modules/wrangler/bin/wrangler.js", "secret", "bulk"],
  {
    input: JSON.stringify({ [name]: value === "-" ? "" : value }),
    encoding: "utf8",
  },
);
process.stdout.write(result.stdout ?? "");
process.stderr.write(result.stderr ?? "");
process.exitCode = result.status ?? 1;
