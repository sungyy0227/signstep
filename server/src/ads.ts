import { ApiError } from "./errors";
import { boundedBody } from "./contract";
// Presentation decision 2026-11-09: the demo reward is granted at once (was 5 s).
export const DEMO_WATCH_MS = 0;
export function demoComplete(started: number, now: number) {
  return now - started >= DEMO_WATCH_MS;
}
export async function readGrantId(request: Request): Promise<string> {
  let b: unknown;
  try {
    b = JSON.parse(new TextDecoder().decode(await boundedBody(request, 1024)));
  } catch (e) {
    if (e instanceof ApiError) throw e;
    throw new ApiError(400, "INVALID_REQUEST");
  }
  if (
    !b ||
    typeof b !== "object" ||
    Object.keys(b).join() !== "grantId" ||
    typeof (b as any).grantId !== "string" ||
    !/^[0-9a-f-]{36}$/.test((b as any).grantId)
  )
    throw new ApiError(400, "INVALID_REQUEST");
  return (b as { grantId: string }).grantId;
}
