import { MissionQuota } from "./quota";
import { verifyDemoToken } from "./access";
import { parseInterpretRequest, parseSubmission } from "./contract";
import { judge } from "./judge";
import { evaluatePolicy } from "./policy";
import { MODEL, POLICY_VERSION } from "./missions";
import { INTERPRET_MODEL, TAXONOMY_VERSION, interpret } from "./interpret";
import { ApiError, failure, respond, type Receipt } from "./errors";
export { MissionQuota };
export interface Env {
  QUOTA: DurableObjectNamespace<MissionQuota>;
  JEV_API_KEY: string;
  OPENAI_API_KEY: string;
  DEMO_SIGNING_KEY: string;
  REVOKED_JTIS: string;
  SERVICE_ENABLED: string;
}
interface Paid {
  id: string;
  payloadHash: string;
  run(): Promise<{ body: unknown; inputTokens: number; outputTokens: number }>;
}
const ROUTES: Record<
  string,
  {
    // Each feature has its own quota instance, so limits and future per-user allowances stay separate.
    quota: string;
    model: string;
    key(env: Env): string;
    parse(request: Request, env: Env): Promise<Paid>;
  }
> = {
  "/v1/missions/evaluate": {
    quota: "global-v1",
    model: MODEL,
    key: (env) => env.JEV_API_KEY,
    async parse(request, env) {
      const s = await parseSubmission(request);
      return {
        id: s.attemptId,
        payloadHash: s.payloadHash,
        async run() {
          const result = await judge(s.photo, s.missionId, env.JEV_API_KEY);
          return {
            body: {
              attemptId: s.attemptId,
              missionId: s.missionId,
              ...evaluatePolicy(result),
              policyVersion: POLICY_VERSION,
              modelVersion: MODEL,
            },
            inputTokens: result.inputTokens ?? 0,
            outputTokens: result.outputTokens ?? 0,
          };
        },
      };
    },
  },
  "/v1/signs/interpret": {
    quota: "interpret-v1",
    model: INTERPRET_MODEL,
    key: (env) => env.OPENAI_API_KEY,
    async parse(request, env) {
      const s = await parseInterpretRequest(request);
      return {
        id: s.requestId,
        payloadHash: s.payloadHash,
        async run() {
          const result = await interpret(s.photo, env.OPENAI_API_KEY);
          return {
            body: {
              requestId: s.requestId,
              ...result.interpretation,
              taxonomyVersion: TAXONOMY_VERSION,
              modelVersion: INTERPRET_MODEL,
            },
            inputTokens: result.inputTokens,
            outputTokens: result.outputTokens,
          };
        },
      };
    },
  },
};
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
    const route = ROUTES[path];
    if (!route)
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
      if (env.SERVICE_ENABLED !== "true" || !route.key(env))
        throw new ApiError(503, "SERVICE_UNAVAILABLE");
      const auth = request.headers.get("Authorization") ?? "";
      if (!auth.startsWith("Bearer "))
        throw new ApiError(401, "ACCESS_REQUIRED");
      const principal = await verifyDemoToken(
        auth.slice(7),
        env.DEMO_SIGNING_KEY,
        env.REVOKED_JTIS,
      );
      const paid = await route.parse(request, env);
      const quota = env.QUOTA.get(env.QUOTA.idFromName(route.quota));
      const reservation = {
        sub: principal.sub,
        attemptId: paid.id,
        payloadHash: paid.payloadHash,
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
          const result = await paid.run();
          usage = {
            inputTokens: result.inputTokens,
            outputTokens: result.outputTokens,
          };
          receipt = { status: 200, body: result.body };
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
            route: route.quota,
            model: route.model,
            policy: route.quota === "global-v1" ? POLICY_VERSION : TAXONOMY_VERSION,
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
