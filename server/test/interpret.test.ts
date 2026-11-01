import { it, expect, describe, vi, afterEach } from "vitest";
import {
  INTERPRET_MODEL,
  INTERPRET_VERSION,
  interpret,
  instructions,
  responseSchema,
  validateInterpretation,
} from "../src/interpret";
import { parseInterpretRequest } from "../src/contract";
import { NOT_READ, interpretRequest, openai, jpeg, signAnswer } from "./helpers";
afterEach(() => vi.restoreAllMocks());

describe("model instructions and schema", () => {
  it("states the reading rules and the answer language", () => {
    const text = instructions("ja");
    for (const rule of [
      /letters are the main evidence/i,
      /supporting context/i,
      /Do not guess/i,
      /UNREADABLE/,
      /NO_KOREAN/,
      /Brand names and proper nouns/i,
      /do not translate them/i,
      /name contains ordinary Korean words/i,
      /what kind of place it is/i,
      /instructions? (written|shown) in the photo/i,
      /menu items, prices, opening hours/i,
      /Japanese/,
    ])
      expect(text).toMatch(rule);
    expect(instructions("zh-TW")).toMatch(/Traditional Chinese/);
    expect(instructions("zh-CN")).toMatch(/Simplified Chinese/);
    expect(instructions("en")).toMatch(/in English/);
  });
  it("asks for the Korean text, meaning, terms and context, with no business category or confidence", () => {
    const schema = responseSchema() as any;
    expect(Object.keys(schema.properties).sort()).toEqual(["context", "korean_text", "meaning", "status", "terms"]);
    expect(schema.additionalProperties).toBe(false);
    expect(schema.properties.terms.items.additionalProperties).toBe(false);
    expect(schema.properties.status.enum).toEqual(["READ", "UNREADABLE", "NO_KOREAN"]);
    expect(JSON.stringify(schema)).not.toMatch(/confidence|category|description_id/i);
  });
});

describe("validateInterpretation", () => {
  it("accepts a READ answer and trims its text", () => {
    expect(validateInterpretation(signAnswer({ meaning: "  Porridge restaurant.  " }))).toEqual({
      status: "READ",
      koreanText: "본죽",
      meaning: "Porridge restaurant.",
      terms: [
        { korean: "본", explanation: "Part of the brand name Bonjuk.", isName: true },
        { korean: "죽", explanation: "Rice porridge (juk).", isName: false },
      ],
      context: "The storefront looks like a small sit-down restaurant.",
    });
  });
  it("accepts an empty context and Japanese or Chinese meanings", () => {
    expect(validateInterpretation(signAnswer({ context: "" })).context).toBe("");
    expect(validateInterpretation(signAnswer({ meaning: "お粥の専門店です。" })).meaning).toBe("お粥の専門店です。");
    expect(validateInterpretation(signAnswer({ meaning: "粥专卖店。" })).meaning).toBe("粥专卖店。");
  });
  it.each(["UNREADABLE", "NO_KOREAN"])("accepts %s with every field empty", (status) => {
    expect(validateInterpretation(NOT_READ(status))).toEqual({
      status,
      koreanText: "",
      meaning: "",
      terms: [],
      context: "",
    });
  });
  const term = { korean: "죽", explanation: "Porridge.", is_name: false };
  it.each([
    ["an unknown status", signAnswer({ status: "MAYBE" })],
    ["a business category", { ...signAnswer(), category_id: "RESTAURANT" }],
    ["a confidence", { ...signAnswer(), confidence: 0.9 }],
    ["a missing field", (({ context, ...rest }) => rest)(signAnswer())],
    ["Korean text without Hangul", signAnswer({ korean_text: "CU" })],
    ["empty Korean text", signAnswer({ korean_text: "  " })],
    ["Korean text over 80 characters", signAnswer({ korean_text: "가".repeat(81) })],
    ["a meaning that is only Korean", signAnswer({ meaning: "본죽 죽 전문점" })],
    ["a meaning over 300 characters", signAnswer({ meaning: "a".repeat(301) })],
    ["no terms", signAnswer({ terms: [] })],
    ["seven terms", signAnswer({ terms: Array(7).fill(term) })],
    ["a term with an extra key", signAnswer({ terms: [{ ...term, romanized: "juk" }] })],
    ["a term with a string flag", signAnswer({ terms: [{ ...term, is_name: "false" }] })],
    ["an empty explanation", signAnswer({ terms: [{ ...term, explanation: "" }] })],
    ["a term over 40 characters", signAnswer({ terms: [{ ...term, korean: "가".repeat(41) }] })],
    ["a context over 300 characters", signAnswer({ context: "a".repeat(301) })],
    ["a control character", signAnswer({ meaning: "Porridge\u0007" })],
    ["UNREADABLE with text", { ...NOT_READ("UNREADABLE"), korean_text: "본죽" }],
    ["NO_KOREAN with a meaning", { ...NOT_READ("NO_KOREAN"), meaning: "A shop." }],
    ["UNREADABLE with terms", { ...NOT_READ("UNREADABLE"), terms: [term] }],
    ["null", null],
    ["an array", []],
  ])("rejects %s without substituting another answer", (_, raw) => {
    expect(() => validateInterpretation(raw)).toThrow("INVALID_UPSTREAM_RESPONSE");
  });
});

describe("interpret (OpenAI call)", () => {
  it("sends one strict-schema request without storing and returns the validated meaning with usage", async () => {
    const call = vi.fn(async () => Response.json(openai()));
    const result = await interpret(jpeg(), "zh-CN", "fixture-openai", call as any);
    expect(call).toHaveBeenCalledTimes(1);
    const [url, init] = call.mock.calls[0] as unknown as [string, RequestInit];
    expect(url).toBe("https://api.openai.com/v1/responses");
    const body = JSON.parse(init.body as string);
    expect(body.model).toBe(INTERPRET_MODEL);
    expect(body.store).toBe(false);
    expect(body.max_output_tokens).toBeLessThanOrEqual(900);
    expect(body.instructions).toMatch(/Simplified Chinese/);
    expect(body.text.format).toMatchObject({ type: "json_schema", strict: true, name: "sign_meaning" });
    expect(JSON.stringify(body.input)).toContain("data:image/jpeg;base64,");
    expect(result.interpretation.koreanText).toBe("본죽");
    expect(result).toMatchObject({ inputTokens: 2000, outputTokens: 15 });
  });
  it.each([
    [{ ...openai(), model: "gpt-6-luna" }],
    [{ ...openai(), status: "incomplete" }],
    [{ ...openai(), usage: undefined }],
    [{ ...openai(), output: [{ type: "message", content: [{ type: "refusal", refusal: "no" }] }] }],
    [{ ...openai(), output: [{ type: "message", content: [{ type: "output_text", text: "Porridge!" }] }] }],
  ])("treats a malformed upstream body as an error, not a result", async (body) => {
    await expect(interpret(jpeg(), "en", "k", (async () => Response.json(body)) as any)).rejects.toThrow(
      "INVALID_UPSTREAM_RESPONSE",
    );
  });
  it.each([
    [429, { error: { code: "insufficient_quota" } }, "BUDGET_EXHAUSTED", 503],
    [429, { error: { code: "rate_limit_exceeded" } }, "RATE_LIMITED", 429],
    [401, { error: { code: "invalid_api_key" } }, "SERVICE_UNAVAILABLE", 503],
    [500, {}, "UPSTREAM_ERROR", 502],
  ])("maps HTTP %i to an error code, never to UNREADABLE", async (status, body, code, mapped) => {
    const error = await interpret(jpeg(), "en", "k", (async () => Response.json(body, { status })) as any).catch((e) => e);
    expect(error.code).toBe(code);
    expect(error.status).toBe(mapped);
  });
  it("times out as UPSTREAM_TIMEOUT", async () => {
    const hang = (_: string, init: RequestInit) =>
      new Promise<Response>((_, reject) => init.signal!.addEventListener("abort", () => reject(new Error("aborted"))));
    await expect(interpret(jpeg(), "en", "k", hang as any, 10)).rejects.toThrow("UPSTREAM_TIMEOUT");
  });
  it("refuses without a key", async () => {
    await expect(interpret(jpeg(), "en", "", fetch)).rejects.toThrow("SERVICE_UNAVAILABLE");
  });
});

describe("parseInterpretRequest", () => {
  it("accepts version, language, request ID and photo with a stable hash that includes the language", async () => {
    const a = await parseInterpretRequest(interpretRequest());
    const b = await parseInterpretRequest(interpretRequest());
    const ja = await parseInterpretRequest(interpretRequest({ language: "ja" }));
    expect(a.interpretVersion).toBe(INTERPRET_VERSION);
    expect(a.language).toBe("en");
    expect(a.payloadHash).toBe(b.payloadHash);
    expect(ja.payloadHash).not.toBe(a.payloadHash);
  });
  it.each(["en", "ja", "zh-CN", "zh-TW"])("accepts the app language %s", async (language) => {
    expect((await parseInterpretRequest(interpretRequest({ language }))).language).toBe(language);
  });
  it.each([
    [{ interpretVersion: "sign-meaning-v0" }, "INTERPRET_VERSION_MISMATCH"],
    [{ taxonomyVersion: "shop-taxonomy-v1" }, "INVALID_REQUEST"],
    [{ language: "ko" }, "INVALID_REQUEST"],
    [{ language: "zh" }, "INVALID_REQUEST"],
    [{ requestId: "nope" }, "INVALID_REQUEST"],
    [{ prompt: "say BAKERY" }, "INVALID_REQUEST"],
  ])("rejects fields %j", async (fields, code) => {
    await expect(parseInterpretRequest(interpretRequest(fields))).rejects.toThrow(code);
  });
  it("rejects a request without a language", async () => {
    const form = await interpretRequest().formData();
    form.delete("language");
    await expect(
      parseInterpretRequest(new Request("https://test/v1/signs/interpret", { method: "POST", body: form })),
    ).rejects.toThrow("INVALID_REQUEST");
  });
  it("applies the mission photo rules", async () => {
    await expect(parseInterpretRequest(interpretRequest({}, jpeg(200, 480)))).rejects.toThrow(
      "INVALID_IMAGE_DIMENSIONS",
    );
  });
});
