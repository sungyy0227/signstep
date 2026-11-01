export const id = "12345678-1234-4234-8234-123456789abc";
// Minimal baseline stream for structural boundary tests; not a photographic fixture.
export function jpeg(w = 640, h = 480): Uint8Array {
  return new Uint8Array([
    255,
    216,
    255,
    192,
    0,
    11,
    8,
    h >> 8,
    h & 255,
    w >> 8,
    w & 255,
    1,
    1,
    17,
    0,
    255,
    218,
    0,
    8,
    1,
    1,
    0,
    0,
    63,
    0,
    12,
    34,
    255,
    217,
  ]);
}
export function submission(
  fields: Record<string, string> = {},
  photo = jpeg(),
): Request {
  const form = new FormData();
  for (const [k, v] of Object.entries({
    missionId: "pharmacy",
    missionVersion: "missions-v1",
    attemptId: id,
    ...fields,
  }))
    form.set(k, v);
  form.set("photo", new Blob([photo], { type: "image/jpeg" }), "photo.jpg");
  return new Request("https://test/v1/missions/evaluate", {
    method: "POST",
    body: form,
  });
}
export function upstream(choice = "MATCH", confidence = 0.95) {
  return {
    model: "jev-1.14.0",
    answers: {
      verdict: {
        type: "choice",
        choice,
        confidence,
        probabilities: { MATCH: 0.95, NO_MATCH: 0.03, INSUFFICIENT: 0.02 },
      },
    },
    usage: { input_tokens: 123, output_tokens: 40 },
  };
}
export function interpretRequest(
  fields: Record<string, string> = {},
  photo = jpeg(),
): Request {
  const form = new FormData();
  for (const [k, v] of Object.entries({
    interpretVersion: "sign-meaning-v1",
    language: "en",
    requestId: id,
    ...fields,
  }))
    form.set(k, v);
  form.set("photo", new Blob([photo], { type: "image/jpeg" }), "photo.jpg");
  return new Request("https://test/v1/signs/interpret", {
    method: "POST",
    body: form,
  });
}
/** A READ answer as the model returns it (snake_case). */
export function signAnswer(overrides: Record<string, unknown> = {}) {
  return {
    status: "READ",
    korean_text: "본죽",
    meaning: "Bonjuk, a chain restaurant that serves Korean rice porridge.",
    terms: [
      { korean: "본", explanation: "Part of the brand name Bonjuk.", is_name: true },
      { korean: "죽", explanation: "Rice porridge (juk).", is_name: false },
    ],
    context: "The storefront looks like a small sit-down restaurant.",
    ...overrides,
  };
}
export const NOT_READ = (status: string) => ({ status, korean_text: "", meaning: "", terms: [], context: "" });
export function openai(
  answer: unknown = signAnswer(),
) {
  return {
    model: "gpt-6.1-terra",
    status: "completed",
    output: [
      {
        type: "message",
        content: [{ type: "output_text", text: JSON.stringify(answer) }],
      },
    ],
    usage: { input_tokens: 2000, output_tokens: 15 },
  };
}
