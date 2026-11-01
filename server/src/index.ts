import { readGrantId } from "./ads";
import { MissionQuota } from "./quota";
import { verifyDemoToken } from "./access";
import {
  creditOwner,
  parseInterpretRequest,
  parseSubmission,
} from "./contract";
import { judge } from "./judge";
import { evaluatePolicy } from "./policy";
import { MODEL, POLICY_VERSION } from "./missions";
import { INTERPRET_MODEL, INTERPRET_VERSION, interpret } from "./interpret";
import { ApiError, failure, respond, type Receipt } from "./errors";
export { MissionQuota };
export interface Env {
  QUOTA: DurableObjectNamespace<MissionQuota>;
  JEV_API_KEY: string;
  OPENAI_API_KEY: string;
  DEMO_SIGNING_KEY: string;
  REVOKED_JTIS: string;
  SERVICE_ENABLED: string;
  ADS_MODE?: string;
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
          const result = await interpret(s.photo, s.language, env.OPENAI_API_KEY);
          return {
            body: {
              requestId: s.requestId,
              ...result.interpretation,
              language: s.language,
              interpretVersion: INTERPRET_VERSION,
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
    const adRoute =
      path === "/v1/credits/ads/start" || path === "/v1/credits/ads/complete";
    const route = ROUTES[path];
    if (
      (!route && path !== "/v1/credits" && !adRoute) ||
      (adRoute && env.ADS_MODE !== "demo")
    )
      return respond({
        status: 404,
        body: { error: { code: "NOT_FOUND", retryable: false } },
      });
    if (request.method !== (path === "/v1/credits" ? "GET" : "POST"))
      return respond({
        status: 405,
        body: { error: { code: "METHOD_NOT_ALLOWED", retryable: false } },
      });
    try {
      if (env.SERVICE_ENABLED !== "true" || (route && !route.key(env)))
        throw new ApiError(503, "SERVICE_UNAVAILABLE");
      const auth = request.headers.get("Authorization") ?? "";
      if (!auth.startsWith("Bearer "))
        throw new ApiError(401, "ACCESS_REQUIRED");
      const principal = await verifyDemoToken(
        auth.slice(7),
        env.DEMO_SIGNING_KEY,
        env.REVOKED_JTIS,
      );
      const owner = await creditOwner(request, principal.sub);
      const credits = env.QUOTA.get(env.QUOTA.idFromName("credits-v1"));
      const publicBalance = async () => {
        const b = await credits.balance(owner);
        return {
          dailyFreeRemaining: b.dailyFreeRemaining,
          dailyFreeLimit: b.dailyFreeLimit,
          rewardCredits:
            b.reward.ad + (env.ADS_MODE === "demo" ? b.reward.demo : 0),
          resetsAt: new Date(b.resetsAt).toISOString(),
          adsMode: env.ADS_MODE ?? "off",
        };
      };
      if (path === "/v1/credits")
        return respond({ status: 200, body: await publicBalance() });
      if (path === "/v1/credits/ads/start")
        return respond({ status: 200, body: await credits.startDemoAd(owner) });
      if (path === "/v1/credits/ads/complete") {
        const result = await credits.completeDemoAd(
          owner,
          await readGrantId(request),
        );
        if (result.kind === "missing") throw new ApiError(404, "AD_NOT_FOUND");
        if (result.kind === "tooEarly")
          throw new ApiError(409, "AD_NOT_FINISHED", true);
        return respond({
          status: 200,
          body: {
            grantId: result.grantId,
            reward: result.reward,
            demo: result.demo,
          },
        });
      }
      const paid = await route.parse(request, env);
      const quota = env.QUOTA.get(env.QUOTA.idFromName(route.quota));
      const reservation = {
        sub: principal.sub,
        attemptId: paid.id,
        payloadHash: paid.payloadHash,
      };
      const prior = await quota.lookup(reservation);
      const respondReservation = (r: {
        kind: string;
        receipt?: Receipt;
        retryAfter?: number;
      }): Response => {
        if (r.kind === "cached") return respond(r.receipt!, "cache");
        if (r.kind === "conflict")
          throw new ApiError(409, "IDEMPOTENCY_CONFLICT");
        if (r.kind === "inProgress")
          throw new ApiError(409, "IN_PROGRESS", true, 2);
        if (r.kind === "unrecoverable")
          throw new ApiError(409, "RESULT_UNRECOVERABLE");
        if (r.kind === "limited")
          throw new ApiError(429, "RATE_LIMITED", true, r.retryAfter);
        throw new ApiError(503, "SERVICE_UNAVAILABLE");
      };
      if (prior.kind !== "missing") return respondReservation(prior);
      const hold = {
        owner,
        route: route.quota,
        request: paid.id,
        holder: crypto.randomUUID(),
      };
      const held = await credits.hold({
        ...hold,
        demoEnabled: env.ADS_MODE === "demo",
      });
      if (held.kind === "exhausted")
        return respond({
          status: 402,
          body: {
            error: { code: "CREDITS_EXHAUSTED", retryable: true },
            balance: await publicBalance(),
          },
        });
      if (held.kind === "heldByOther")
        throw new ApiError(409, "IN_PROGRESS", true, 2);
      if (held.kind === "alreadyCommitted") {
        const saved = await quota.lookup(reservation);
        if (saved.kind === "missing")
          throw new ApiError(409, "RESULT_UNRECOVERABLE");
        return respondReservation(saved);
      }
      let reserved;
      try {
        reserved = await quota.reserve(reservation);
      } catch (e) {
        await credits.release(hold);
        throw e;
      }
      if (reserved.kind !== "reserved") {
        await credits.release(hold);
        return respondReservation(reserved);
      }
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
        const body = receipt.body as { status?: string; verdict?: string };
        const billable =
          receipt.status === 200 &&
          (path === "/v1/signs/interpret"
            ? body.status === "READ"
            : body.verdict === "MATCH" || body.verdict === "NO_MATCH");
        let final;
        try {
          final = billable
            ? await credits.commit(hold)
            : await credits.release(hold);
        } catch (e) {
          console.log(
            JSON.stringify({
              event: "creditSettlementFailed",
              route: route.quota,
            }),
          );
          throw e;
        } finally {
          // Preserve the paid result even if settlement's reply is lost. Never invoke the model again.
          await quota.complete(reservation, receipt);
        }
        console.log(
          JSON.stringify({
            requestId: crypto.randomUUID(),
            route: route.quota,
            model: route.model,
            policy:
              route.quota === "global-v1" ? POLICY_VERSION : INTERPRET_VERSION,
            status: receipt.status,
            elapsedMs: Date.now() - start,
            lateAfterExpiry: final.state === "expired",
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
