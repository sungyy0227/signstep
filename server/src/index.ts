import { MissionQuota } from "./quota";
import { verifyDemoToken } from "./access";
import { parseSubmission } from "./contract";
import { judge } from "./judge";
import { evaluatePolicy } from "./policy";
import { MODEL, POLICY_VERSION } from "./missions";
import { ApiError, failure, respond, type Receipt } from "./errors";
export { MissionQuota };
export interface Env {
  QUOTA: DurableObjectNamespace<MissionQuota>;
  JEV_API_KEY: string;
  DEMO_SIGNING_KEY: string;
  REVOKED_JTIS: string;
  SERVICE_ENABLED: string;
}
export default {
  async fetch(
    request: Request,
    env: Env,
    ctx: ExecutionContext,
  ): Promise<Response> {
    const path = new URL(request.url).pathname;
    if (path === "/health" && request.method === "GET")
      return respond({
        status: 200,
        body: {
          status: env.SERVICE_ENABLED === "true" ? "ok" : "disabled",
          version: "0.1.0",
        },
      });
    if (path !== "/v1/missions/evaluate")
      return respond({
        status: 404,
        body: { error: { code: "NOT_FOUND", retryable: false } },
      });
    if (request.method !== "POST")
      return respond({
        status: 405,
        body: { error: { code: "METHOD_NOT_ALLOWED", retryable: false } },
      });
    try {
      if (env.SERVICE_ENABLED !== "true" || !env.JEV_API_KEY)
        throw new ApiError(503, "SERVICE_UNAVAILABLE");
      const auth = request.headers.get("Authorization") ?? "";
      if (!auth.startsWith("Bearer "))
        throw new ApiError(401, "ACCESS_REQUIRED");
      const principal = await verifyDemoToken(
        auth.slice(7),
        env.DEMO_SIGNING_KEY,
        env.REVOKED_JTIS,
      );
      const s = await parseSubmission(request);
      const quota = env.QUOTA.get(env.QUOTA.idFromName("global-v1"));
      const reservation = {
        sub: principal.sub,
        attemptId: s.attemptId,
        payloadHash: s.payloadHash,
      };
      const reserved = await quota.reserve(reservation);
      if (reserved.kind === "cached")
        return respond(reserved.receipt!, "cache");
      if (reserved.kind === "conflict")
        throw new ApiError(409, "IDEMPOTENCY_CONFLICT");
      if (reserved.kind === "inProgress")
        throw new ApiError(409, "IN_PROGRESS", true, 2);
      if (reserved.kind === "unrecoverable")
        throw new ApiError(409, "RESULT_UNRECOVERABLE");
      if (reserved.kind === "limited")
        throw new ApiError(429, "RATE_LIMITED", true, reserved.retryAfter);
      if (reserved.kind !== "reserved")
        throw new ApiError(503, "SERVICE_UNAVAILABLE");
      // Keep completion alive after client disconnect; a lost receipt is never auto-replayed.
      const execution = (async () => {
        const start = Date.now();
        let receipt: Receipt;
        let usage = { inputTokens: 0, outputTokens: 0 };
        try {
          const result = await judge(s.photo, s.missionId, env.JEV_API_KEY);
          usage = {
            inputTokens: result.inputTokens ?? 0,
            outputTokens: result.outputTokens ?? 0,
          };
          receipt = {
            status: 200,
            body: {
              attemptId: s.attemptId,
              missionId: s.missionId,
              ...evaluatePolicy(result),
              policyVersion: POLICY_VERSION,
              modelVersion: MODEL,
            },
          };
        } catch (e) {
          receipt = failure(e);
          // The receipt is terminal: same-ID retries must never trigger another paid call.
          const error = (receipt.body as { error: { code: string } }).error;
          receipt = {
            status: receipt.status,
            body: { error: { code: error.code, retryable: false } },
          };
        }
        await quota.complete(reservation, receipt);
        console.log(
          JSON.stringify({
            requestId: crypto.randomUUID(),
            model: MODEL,
            policy: POLICY_VERSION,
            status: receipt.status,
            elapsedMs: Date.now() - start,
            ...usage,
          }),
        );
        return respond(receipt, "upstream");
      })();
      ctx.waitUntil(
        execution.then(
          () => {},
          () => {},
        ),
      );
      return await execution;
    } catch (e) {
      return respond(failure(e));
    }
  },
} satisfies ExportedHandler<Env>;
