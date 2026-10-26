import { it, expect, vi } from "vitest";
import { judge } from "../src/judge";
import { jpeg, upstream } from "./helpers";
it("sends image and server mission in single request", async () => {
  const call = vi.fn(async () => Response.json(upstream()));
  const result = await judge(jpeg(), "pharmacy", "fixture-key", call);
  expect(result.choice).toBe("MATCH");
  const [url, init] = call.mock.calls[0] as any;
  expect(url).toBe("https://api.typesafe.ai/v1/systemone");
  const b = JSON.parse(init.body);
  expect(b.state.mission).toContain("medicine");
  expect(Object.values(b.assets)[0]).toMatchObject({
    type: "image",
    format: "jpg",
  });
  expect(init.headers["TypeSafe-Danger-Zone-Images"]).toBe("true");
});
it.each([
  [402, "BUDGET_EXHAUSTED"],
  [429, "RATE_LIMITED"],
  [500, "UPSTREAM_ERROR"],
])("maps upstream %s", async (status, error) => {
  const call = vi.fn(
    async () => new Response("private upstream body", { status }),
  );
  await expect(judge(jpeg(), "pharmacy", "key", call)).rejects.toThrow(error);
  expect(call).toHaveBeenCalledTimes(1);
});
it.each(["model", "confidence", "choice", "probabilities", "json"])(
  "rejects invalid response %s",
  async (field) => {
    const b: any = upstream();
    if (field === "model") b.model = "other";
    if (field === "confidence") delete b.answers.verdict.confidence;
    if (field === "choice") b.answers.verdict.choice = "YES";
    if (field === "probabilities") b.answers.verdict.probabilities.MATCH = -1;
    await expect(
      judge(jpeg(), "pharmacy", "key", async () =>
        field === "json" ? new Response("bad") : Response.json(b),
      ),
    ).rejects.toThrow("INVALID_UPSTREAM_RESPONSE");
  },
);
it("times out without retry", async () => {
  const call = vi.fn(
    (_u: any, o: any) =>
      new Promise<Response>((_r, reject) =>
        o.signal.addEventListener("abort", () =>
          reject(new DOMException("aborted", "AbortError")),
        ),
      ),
  );
  await expect(judge(jpeg(), "pharmacy", "key", call, 10)).rejects.toThrow(
    "UPSTREAM_TIMEOUT",
  );
  expect(call).toHaveBeenCalledTimes(1);
});
