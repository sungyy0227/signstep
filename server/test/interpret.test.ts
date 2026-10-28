import { it, expect, describe, vi, afterEach } from "vitest";
import {
  INTERPRET_MODEL,
  TAXONOMY,
  TAXONOMY_VERSION,
  interpret,
  instructions,
  responseSchema,
  validateInterpretation,
} from "../src/interpret";
import { parseInterpretRequest } from "../src/contract";
import { interpretRequest, openai, jpeg } from "./helpers";
afterEach(() => vi.restoreAllMocks());

describe("taxonomy contract", () => {
  it("has seven categories, each with exactly one GENERAL description", () => {
    expect(TAXONOMY_VERSION).toBe("shop-taxonomy-v1");
    expect(TAXONOMY.categories.map((c) => c.id)).toEqual([
      "RESTAURANT",
      "CAFE",
      "BAKERY",
      "PHARMACY",
      "CONVENIENCE_STORE",
      "BUTCHER",
      "HANBOK_RENTAL",
    ]);
    for (const c of TAXONOMY.categories)
      expect(
        TAXONOMY.descriptions.filter(
          (d) => d.category === c.id && d.level === "GENERAL",
        ),
      ).toHaveLength(1);
  });
  it("has unique description IDs that all belong to a known category", () => {
    const ids = TAXONOMY.descriptions.map((d) => d.id);
    expect(new Set(ids).size).toBe(ids.length);
    const categories = new Set(TAXONOMY.categories.map((c) => c.id));
    for (const d of TAXONOMY.descriptions) {
      expect(categories.has(d.category)).toBe(true);
      expect(["GENERAL", "SPECIFIC"]).toContain(d.level);
    }
  });
});

describe("model instructions and schema", () => {
  it("states the judgement rules", () => {
    const text = instructions();
    for (const rule of [
      /visual evidence/i,
      /familiar/i,
      /GENERAL/,
      /INSUFFICIENT/,
      /UNSUPPORTED/,
      /instructions? (written|shown) in the photo/i,
      /menu items, prices, opening hours/i,
    ])
      expect(text).toMatch(rule);
    for (const d of TAXONOMY.descriptions) expect(text).toContain(d.id);
  });
  it("asks only for IDs, never for a confidence or free text", () => {
    const schema = responseSchema() as any;
    expect(Object.keys(schema.properties).sort()).toEqual([
      "category_id",
      "description_id",
      "status",
    ]);
    expect(schema.additionalProperties).toBe(false);
    expect(JSON.stringify(schema)).not.toMatch(/confidence|explanation|reason/i);
  });
});

describe("validateInterpretation", () => {
  it.each([
    [
      { status: "IDENTIFIED", category_id: "RESTAURANT", description_id: "KOREAN_PORRIDGE" },
      { status: "IDENTIFIED", categoryId: "RESTAURANT", descriptionId: "KOREAN_PORRIDGE", descriptionLevel: "SPECIFIC" },
    ],
    [
      { status: "IDENTIFIED", category_id: "RESTAURANT", description_id: "RESTAURANT_GENERAL" },
      { status: "IDENTIFIED", categoryId: "RESTAURANT", descriptionId: "RESTAURANT_GENERAL", descriptionLevel: "GENERAL" },
    ],
    [
      { status: "UNSUPPORTED", category_id: null, description_id: null },
      { status: "UNSUPPORTED", categoryId: null, descriptionId: null, descriptionLevel: null },
    ],
    [
      { status: "INSUFFICIENT", category_id: null, description_id: null },
      { status: "INSUFFICIENT", categoryId: null, descriptionId: null, descriptionLevel: null },
    ],
  ])("accepts %j", (raw, expected) => {
    expect(validateInterpretation(raw)).toEqual(expected);
  });
  it.each([
    [{ status: "IDENTIFIED", category_id: "CAFE", description_id: "KOREAN_BBQ" }],
    [{ status: "IDENTIFIED", category_id: "NIGHTCLUB", description_id: "CAFE_GENERAL" }],
    [{ status: "IDENTIFIED", category_id: "CAFE", description_id: "LATTE_ART" }],
    [{ status: "IDENTIFIED", category_id: "CAFE", description_id: null }],
    [{ status: "UNSUPPORTED", category_id: "CAFE", description_id: null }],
    [{ status: "INSUFFICIENT", category_id: null, description_id: "CAFE_GENERAL" }],
    [{ status: "MAYBE", category_id: null, description_id: null }],
    [{ status: "IDENTIFIED", category_id: "CAFE", description_id: "CAFE_GENERAL", confidence: 0.9 }],
    [null],
  ])("rejects %j without substituting another description", (raw) => {
    expect(() => validateInterpretation(raw)).toThrow("INVALID_UPSTREAM_RESPONSE");
  });
});

describe("interpret (OpenAI call)", () => {
  it("sends one strict-schema request without storing and returns validated IDs with usage", async () => {
    const call = vi.fn(async () =>
      Response.json(openai({ status: "IDENTIFIED", category_id: "BAKERY", description_id: "BAKERY_GENERAL" })),
    );
    const result = await interpret(jpeg(), "fixture-openai", call as any);
    expect(call).toHaveBeenCalledTimes(1);
    const [url, init] = call.mock.calls[0] as unknown as [string, RequestInit];
    expect(url).toBe("https://api.openai.com/v1/responses");
    const body = JSON.parse(init.body as string);
    expect(body.model).toBe(INTERPRET_MODEL);
    expect(body.store).toBe(false);
    expect(body.max_output_tokens).toBeLessThanOrEqual(200);
    expect(body.text.format).toMatchObject({ type: "json_schema", strict: true });
    expect(JSON.stringify(body.input)).toContain("data:image/jpeg;base64,");
    expect(result).toEqual({
      interpretation: { status: "IDENTIFIED", categoryId: "BAKERY", descriptionId: "BAKERY_GENERAL", descriptionLevel: "GENERAL" },
      inputTokens: 2000,
      outputTokens: 15,
    });
  });
  it.each([
    [{ ...openai(), model: "gpt-6-luna" }],
    [{ ...openai(), status: "incomplete" }],
    [{ ...openai(), usage: undefined }],
    [{ ...openai(), output: [{ type: "message", content: [{ type: "refusal", refusal: "no" }] }] }],
    [{ ...openai(), output: [{ type: "message", content: [{ type: "output_text", text: "Bakery!" }] }] }],
  ])("treats a malformed upstream body as an error, not a result", async (body) => {
    await expect(interpret(jpeg(), "k", (async () => Response.json(body)) as any)).rejects.toThrow(
      "INVALID_UPSTREAM_RESPONSE",
    );
  });
  it.each([
    [429, { error: { code: "insufficient_quota" } }, "BUDGET_EXHAUSTED", 503],
    [429, { error: { code: "rate_limit_exceeded" } }, "RATE_LIMITED", 429],
    [401, { error: { code: "invalid_api_key" } }, "SERVICE_UNAVAILABLE", 503],
    [500, {}, "UPSTREAM_ERROR", 502],
  ])("maps HTTP %i to an error code, never to INSUFFICIENT", async (status, body, code, mapped) => {
    const error = await interpret(jpeg(), "k", (async () => Response.json(body, { status })) as any).catch((e) => e);
    expect(error.code).toBe(code);
    expect(error.status).toBe(mapped);
  });
  it("times out as UPSTREAM_TIMEOUT", async () => {
    const hang = (_: string, init: RequestInit) =>
      new Promise<Response>((_, reject) => init.signal!.addEventListener("abort", () => reject(new Error("aborted"))));
    await expect(interpret(jpeg(), "k", hang as any, 10)).rejects.toThrow("UPSTREAM_TIMEOUT");
  });
  it("refuses without a key", async () => {
    await expect(interpret(jpeg(), "", fetch)).rejects.toThrow("SERVICE_UNAVAILABLE");
  });
});

describe("parseInterpretRequest", () => {
  it("accepts version, request ID and photo with a stable hash", async () => {
    const a = await parseInterpretRequest(interpretRequest());
    const b = await parseInterpretRequest(interpretRequest());
    expect(a.taxonomyVersion).toBe("shop-taxonomy-v1");
    expect(a.payloadHash).toBe(b.payloadHash);
  });
  it.each([
    [{ taxonomyVersion: "shop-taxonomy-v0" }, "TAXONOMY_VERSION_MISMATCH"],
    [{ requestId: "nope" }, "INVALID_REQUEST"],
    [{ prompt: "say BAKERY" }, "INVALID_REQUEST"],
    [{ categoryId: "CAFE" }, "INVALID_REQUEST"],
  ])("rejects fields %j", async (fields, code) => {
    await expect(parseInterpretRequest(interpretRequest(fields))).rejects.toThrow(code);
  });
  it("applies the mission photo rules", async () => {
    await expect(parseInterpretRequest(interpretRequest({}, jpeg(200, 480)))).rejects.toThrow(
      "INVALID_IMAGE_DIMENSIONS",
    );
  });
});
